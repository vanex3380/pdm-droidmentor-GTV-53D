package pt.isel.lei.pdm.droidmentor.services.room

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pt.isel.lei.pdm.droidmentor.domain.Conversation
import pt.isel.lei.pdm.droidmentor.domain.Message
import pt.isel.lei.pdm.droidmentor.services.ConversationRepository
import java.util.UUID

// Conversas guardadas em Room: sobrevivem a fechar a app
// Recebe a BD inteira (não só o DAO) para poder abrir transações, como no MyGameVault
class RoomConversationRepository(
    private val database: AppDatabase,
) : ConversationRepository {

    private val dao = database.conversationDao()

    // Histórico: só id e título, da mais recente para a mais antiga
    override val conversations: Flow<List<Conversation>> =
        dao.getAll().map { entities -> entities.map { it.toConversation() } }

    override fun conversation(id: String): Flow<Conversation?> =
        dao.getWithMessages(id).map { it?.toConversation() }

    // Tudo ou nada: se o processo morrer a meio, o SQLite desfaz a transação
    override suspend fun addExchange(
        conversationId: String?,
        title: String,
        question: Message,
        answer: Message,
    ): String = database.withTransaction {
        val id = conversationId ?: UUID.randomUUID().toString().also { newId ->
            dao.insertConversation(ConversationEntity(newId, title, System.currentTimeMillis()))
        }
        insertPair(id, question, answer)
        id
    }

    // Apagar e inserir na mesma transação: nunca se perde o fim da conversa sem o par novo
    override suspend fun rewrite(conversationId: String, fromIndex: Int, question: Message, answer: Message) {
        database.withTransaction {
            val ids = dao.getMessageIds(conversationId)
            val fromId = ids.getOrNull(fromIndex)
                ?: throw IllegalArgumentException("Posição inválida: $fromIndex")
            dao.deleteMessagesFrom(conversationId, fromId)
            insertPair(conversationId, question, answer) // ids novos > os que ficaram: a ordem mantém-se
        }
    }

    // Os Flows do histórico e da conversa voltam a emitir sozinhos
    override suspend fun delete(id: String) {
        dao.deleteConversation(id)
    }

    private suspend fun insertPair(conversationId: String, question: Message, answer: Message) {
        dao.insertMessage(MessageEntity(conversationId = conversationId, role = question.role, text = question.text))
        dao.insertMessage(MessageEntity(conversationId = conversationId, role = answer.role, text = answer.text))
    }
}
