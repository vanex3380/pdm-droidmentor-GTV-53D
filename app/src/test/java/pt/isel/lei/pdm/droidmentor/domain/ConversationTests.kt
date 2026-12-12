package pt.isel.lei.pdm.droidmentor.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConversationTests {

    private val base = Conversation(
        id = "1",
        title = "Teste",
        messages = listOf(
            Message(Role.USER, "Olá"),
            Message(Role.MODEL, "Viva!"),
        ),
    )

    // Duas trocas completas: posições 0..3
    private val twoExchanges = Conversation(
        id = "2",
        title = "Duas trocas",
        messages = listOf(
            Message(Role.USER, "P1"), Message(Role.MODEL, "R1"),
            Message(Role.USER, "P2"), Message(Role.MODEL, "R2"),
        ),
    )

    private val newQuestion = Message(Role.USER, "P2 editada")
    private val newAnswer = Message(Role.MODEL, "R2 nova")

    @Test
    fun `addMessage acrescenta no fim`() {
        val r = base.addMessage(Message(Role.USER, "Nova"))
        assertEquals(3, r.messages.size)
        assertEquals("Nova", r.messages.last().text)
    }

    @Test
    fun `addMessage nao altera a conversa original`() {
        base.addMessage(Message(Role.USER, "Nova"))
        assertEquals(2, base.messages.size)
    }

    @Test
    fun `addMessage preserva o papel da mensagem`() {
        val r = base.addMessage(Message(Role.MODEL, "Resposta"))
        assertEquals(Role.MODEL, r.messages.last().role)
    }

    @Test
    fun `rewriteFrom mantem as mensagens anteriores e substitui as seguintes`() {
        val r = twoExchanges.rewriteFrom(2, newQuestion, newAnswer)
        assertEquals(
            listOf(Message(Role.USER, "P1"), Message(Role.MODEL, "R1"), newQuestion, newAnswer),
            r.messages,
        )
    }

    @Test
    fun `rewriteFrom na primeira pergunta substitui a conversa toda e mantem o titulo`() {
        val r = twoExchanges.rewriteFrom(0, newQuestion, newAnswer)
        assertEquals(listOf(newQuestion, newAnswer), r.messages)
        assertEquals("Duas trocas", r.title)
    }

    @Test
    fun `rewriteFrom nao altera a conversa original`() {
        twoExchanges.rewriteFrom(2, newQuestion, newAnswer)
        assertEquals(4, twoExchanges.messages.size)
        assertEquals("P2", twoExchanges.messages[2].text)
    }

    @Test
    fun `rewriteFrom a partir de uma resposta do modelo e recusado`() {
        assertThrows(IllegalArgumentException::class.java) {
            twoExchanges.rewriteFrom(1, newQuestion, newAnswer)
        }
    }

    @Test
    fun `rewriteFrom com posicao inexistente e recusado`() {
        assertThrows(IllegalArgumentException::class.java) {
            twoExchanges.rewriteFrom(4, newQuestion, newAnswer)
        }
    }
}
