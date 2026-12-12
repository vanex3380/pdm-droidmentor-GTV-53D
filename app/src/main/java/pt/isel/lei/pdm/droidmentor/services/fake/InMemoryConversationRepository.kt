package pt.isel.lei.pdm.droidmentor.services.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import pt.isel.lei.pdm.droidmentor.domain.Conversation
import pt.isel.lei.pdm.droidmentor.domain.Message
import pt.isel.lei.pdm.droidmentor.domain.Role
import pt.isel.lei.pdm.droidmentor.services.ConversationRepository
import java.util.UUID

// Repositório em memória, usado nos testes (a app usa o RoomConversationRepository)
// Cada escrita é um único update, por isso também é atómica
class InMemoryConversationRepository : ConversationRepository {

    // Estado atual: id -> conversa. StateFlow avisa os observadores a cada mudança
    private val store = MutableStateFlow(sampleConversations.associateBy { it.id })

    override val conversations: Flow<List<Conversation>> =
        store.map { it.values.toList() }

    override fun conversation(id: String): Flow<Conversation?> =
        store.map { it[id] }

    override suspend fun addExchange(
        conversationId: String?,
        title: String,
        question: Message,
        answer: Message,
    ): String {
        val id = conversationId ?: UUID.randomUUID().toString()
        store.update { current ->
            val conversation = current[id] ?: Conversation(id = id, title = title)
            current + (id to conversation.addMessage(question).addMessage(answer)) // domínio imutável
        }
        return id
    }

    override suspend fun rewrite(conversationId: String, fromIndex: Int, question: Message, answer: Message) {
        store.update { current ->
            val conversation = current[conversationId] ?: return@update current
            current + (conversationId to conversation.rewriteFrom(fromIndex, question, answer)) // regra no domínio
        }
    }

    // As mensagens vivem dentro da Conversation, por isso saem com ela
    override suspend fun delete(id: String) {
        store.update { it - id }
    }
}

// Conversas iniciais usadas pelos testes
private val sampleConversations = listOf(
    Conversation(
        id = "1",
        title = "Abecedário",
        messages = listOf(
            Message(Role.USER, "A"), Message(Role.MODEL, "B"),
            Message(Role.USER, "C"), Message(Role.MODEL, "D"),
        ),
    ),
    Conversation(
        id = "2",
        title = "Contagem",
        messages = listOf(
            Message(Role.USER, "1"), Message(Role.MODEL, "2"),
            Message(Role.USER, "3"), Message(Role.MODEL, "4"),
        ),
    ),
)
