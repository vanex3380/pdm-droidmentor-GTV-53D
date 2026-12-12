package pt.isel.lei.pdm.droidmentor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.isel.lei.pdm.droidmentor.domain.Message
import pt.isel.lei.pdm.droidmentor.domain.Role
import pt.isel.lei.pdm.droidmentor.services.ActiveConversationRepository
import pt.isel.lei.pdm.droidmentor.services.ChatService
import pt.isel.lei.pdm.droidmentor.services.ConnectivityChecker
import pt.isel.lei.pdm.droidmentor.services.ConversationRepository
import pt.isel.lei.pdm.droidmentor.services.InvalidApiKeyException
import pt.isel.lei.pdm.droidmentor.services.MissingApiKeyException
import pt.isel.lei.pdm.droidmentor.services.NoConnectivityException
import pt.isel.lei.pdm.droidmentor.services.RateLimitExceededException
import pt.isel.lei.pdm.droidmentor.services.ServiceUnavailableException

// Máquina de estados do envio
sealed interface ChatStatus {
    data object Idle : ChatStatus
    data object Sending : ChatStatus
    data class Error(val message: String) : ChatStatus
}

// Mensagem a ser editada dentro da bolha: posição na conversa + texto atual
data class Editing(val index: Int, val text: String)

// Tudo o que o ecrã precisa para se desenhar
data class ActiveChatUiState(
    val title: String = "Nova conversa",
    val messages: List<Message> = emptyList(), // mensagens guardadas
    val pending: Message? = null,              // pergunta à espera de resposta (ainda não guardada)
    val cutAt: Int? = null,                    // reescrita em curso: só se mostram as mensagens antes desta posição
    val editing: Editing? = null,              // null = nenhuma bolha em edição
    val input: String = "",                    // texto na caixa de escrita
    val status: ChatStatus = ChatStatus.Idle,
)

class ActiveChatViewModel(
    private val repository: ConversationRepository,
    private val chatService: ChatService,
    private val activeConversation: ActiveConversationRepository,
    private val connectivity: ConnectivityChecker,
) : ViewModel() {

    private val _state = MutableStateFlow(ActiveChatUiState()) // só o VM escreve
    val state: StateFlow<ActiveChatUiState> = _state.asStateFlow() // a UI só lê

    private var conversationId: String? = null // null = conversa ainda não criada
    private var observationJob: Job? = null    // observação da conversa aberta
    private var session = 0                    // muda sempre que se troca de conversa

    // Nova conversa: só é criada no repositório quando a primeira troca tiver sucesso
    fun startNew() = reset()

    // O utilizador saiu da conversa: deixa de ser a conversa ativa
    fun close() = reset()

    // Regra de arranque: true se havia uma conversa ativa e ela foi reaberta
    suspend fun restoreActiveConversation(): Boolean {
        val id = activeConversation.activeConversationId.first() ?: return false
        if (id == conversationId) return true // já está aberta (ex.: rotação)
        if (repository.conversation(id).first() == null) {
            activeConversation.clear() // a conversa já não existe
            return false
        }
        open(id)
        return true
    }

    // Abre uma conversa existente
    fun open(id: String) {
        session++
        _state.value = ActiveChatUiState()
        observe(id)
    }

    fun onInputChange(text: String) {
        _state.update { it.copy(input = text) }
    }

    fun send() {
        val text = _state.value.input.trim()
        if (text.isEmpty() || isBusy()) return // evita envio duplo

        // Requisito: verificar a rede antes de qualquer pedido; o texto fica na caixa
        if (!connectivity.isOnline()) {
            _state.update { it.copy(status = ChatStatus.Error(OFFLINE_MESSAGE)) }
            return
        }

        val question = Message(Role.USER, text)
        val id = conversationId
        val mySession = session
        _state.update { it.copy(input = "", pending = question, status = ChatStatus.Sending) }

        viewModelScope.launch { // sobrevive à rotação
            // Stateless: histórico guardado + a nova pergunta
            val saved = id?.let { repository.conversation(it).first()?.messages }.orEmpty()

            chatService.reply(saved + question)
                .onSuccess { answer ->
                    // Só agora se grava, numa única escrita atómica (cria a conversa se for nova)
                    val targetId = repository.addExchange(id, text.take(TITLE_LENGTH), question, answer)
                    if (session == mySession) { // o utilizador ainda está nesta conversa
                        if (id == null) observe(targetId) // conversa acabada de criar
                        _state.update { it.copy(status = ChatStatus.Idle) }
                    }
                }
                .onFailure { error ->
                    // Nada foi gravado: a pergunta volta para a caixa para tentar de novo
                    if (session == mySession)
                        _state.update {
                            it.copy(
                                pending = null,
                                input = text,
                                status = ChatStatus.Error(error.toUserMessage()),
                            )
                        }
                }
        }
    }

    // ✏️: a bolha da pergunta na posição index passa a caixa de edição
    fun startEdit(index: Int) {
        val message = _state.value.messages.getOrNull(index)
        if (isBusy() || message?.role != Role.USER) return // só perguntas, uma de cada vez
        _state.update { it.copy(editing = Editing(index, message.text), status = ChatStatus.Idle) }
    }

    fun onEditChange(text: String) {
        _state.update { it.copy(editing = it.editing?.copy(text = text)) }
    }

    fun cancelEdit() {
        _state.update { it.copy(editing = null, status = ChatStatus.Idle) }
    }

    // Reenviar: reescreve a conversa a partir da pergunta editada
    fun submitEdit() {
        val editing = _state.value.editing ?: return
        val text = editing.text.trim()
        if (text.isEmpty() || _state.value.status is ChatStatus.Sending) return
        rewrite(editing.index, text, fromEdit = true)
    }

    // 🔄: nova resposta para a mesma pergunta = reescrever a partir dela com o mesmo texto
    fun regenerate(answerIndex: Int) {
        val messages = _state.value.messages
        if (isBusy() || messages.getOrNull(answerIndex)?.role != Role.MODEL) return
        val question = messages.getOrNull(answerIndex - 1) ?: return
        if (question.role != Role.USER) return
        rewrite(answerIndex - 1, question.text, fromEdit = false)
    }

    // Base da edição e da regeneração. Como no send(): só grava se o Gemini responder
    private fun rewrite(fromIndex: Int, text: String, fromEdit: Boolean) {
        val id = conversationId ?: return // só existe reescrita numa conversa guardada

        if (!connectivity.isOnline()) {
            _state.update { it.copy(status = ChatStatus.Error(OFFLINE_MESSAGE)) } // a edição continua aberta
            return
        }

        val question = Message(Role.USER, text)
        val history = _state.value.messages.take(fromIndex) + question // só o que vem antes conta
        val mySession = session
        // O ecrã corta a conversa e mostra a pergunta como pendente; a BD ainda não mudou
        _state.update { it.copy(editing = null, pending = question, cutAt = fromIndex, status = ChatStatus.Sending) }

        viewModelScope.launch {
            chatService.reply(history)
                .onSuccess { answer ->
                    repository.rewrite(id, fromIndex, question, answer) // apagar + inserir, atómico
                    if (session == mySession) _state.update { it.copy(status = ChatStatus.Idle) }
                }
                .onFailure { error ->
                    // Nada mudou na BD: a conversa original volta; numa edição, o texto fica na caixa
                    if (session == mySession)
                        _state.update {
                            it.copy(
                                pending = null,
                                cutAt = null,
                                editing = if (fromEdit) Editing(fromIndex, text) else null,
                                status = ChatStatus.Error(error.toUserMessage()),
                            )
                        }
                }
        }
    }

    // A enviar ou a editar: não se começa outra ação
    private fun isBusy(): Boolean =
        _state.value.status is ChatStatus.Sending || _state.value.editing != null

    private fun reset() {
        session++
        observationJob?.cancel()
        conversationId = null
        _state.value = ActiveChatUiState()
        viewModelScope.launch { activeConversation.clear() } // limpa o registo
    }

    // Passa a observar a conversa: cada mudança no repositório atualiza o ecrã
    private fun observe(id: String) {
        observationJob?.cancel()
        conversationId = id
        observationJob = viewModelScope.launch {
            activeConversation.set(id) // regista-a como conversa ativa
            repository.conversation(id).collect { conversation ->
                if (conversation != null)
                    _state.update {
                        // A troca já está guardada: deixa de haver pendente e corte
                        it.copy(
                            title = conversation.title,
                            messages = conversation.messages,
                            pending = null,
                            cutAt = null,
                        )
                    }
            }
        }
    }

    private companion object {
        const val TITLE_LENGTH = 30
        const val OFFLINE_MESSAGE = "Sem ligação à rede. Tenta novamente mais tarde."
    }
}

// Traduz a falha numa mensagem para o utilizador
private fun Throwable.toUserMessage(): String = when (this) {
    is MissingApiKeyException -> "Configura a chave da API nas definições"
    is InvalidApiKeyException -> "A chave da API não é válida"
    is RateLimitExceededException -> "Limite de pedidos atingido. Tenta daqui a pouco"
    is ServiceUnavailableException -> "O serviço está indisponível. Tenta mais tarde"
    is NoConnectivityException -> "Sem ligação, ou o servidor demorou demasiado"
    else -> "Não foi possível obter resposta"
}
