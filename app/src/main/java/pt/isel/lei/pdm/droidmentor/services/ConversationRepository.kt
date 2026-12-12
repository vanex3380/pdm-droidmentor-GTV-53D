package pt.isel.lei.pdm.droidmentor.services

import kotlinx.coroutines.flow.Flow
import pt.isel.lei.pdm.droidmentor.domain.Conversation
import pt.isel.lei.pdm.droidmentor.domain.Message

// Contrato para guardar e ler conversas (fonte de verdade offline)
// Só há escritas atómicas: ou fica a troca completa, ou não fica nada
interface ConversationRepository {
    // Flow: quem observa recebe cada alteração automaticamente
    val conversations: Flow<List<Conversation>>

    // null se a conversa não existir
    fun conversation(id: String): Flow<Conversation?>

    // Grava pergunta + resposta; se conversationId for null cria a conversa com este título
    // Devolve o id da conversa
    suspend fun addExchange(conversationId: String?, title: String, question: Message, answer: Message): String

    // Apaga as mensagens a partir de fromIndex e grava o novo par no lugar delas
    suspend fun rewrite(conversationId: String, fromIndex: Int, question: Message, answer: Message)

    // Apaga a conversa e todas as suas mensagens (se não existir, não faz nada)
    suspend fun delete(id: String)
}
