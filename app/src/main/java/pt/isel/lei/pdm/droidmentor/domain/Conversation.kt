package pt.isel.lei.pdm.droidmentor.domain

data class Conversation(
    val id: String,
    val title: String,
    val messages: List<Message> = emptyList(),
) {
    fun addMessage(message: Message): Conversation =
        copy(messages = messages + message)

    // Reescrita: mantém as mensagens antes de index e troca o resto pelo novo par
    fun rewriteFrom(index: Int, question: Message, answer: Message): Conversation {
        require(index in messages.indices) { "Posição inválida: $index" }
        require(messages[index].role == Role.USER) { "Só se reescreve a partir de uma pergunta" }
        return copy(messages = messages.take(index) + question + answer)
    }
}
