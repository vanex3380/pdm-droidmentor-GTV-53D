package pt.isel.lei.pdm.droidmentor.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import pt.isel.lei.pdm.droidmentor.MainDispatcherRule
import pt.isel.lei.pdm.droidmentor.services.fake.InMemoryActiveConversationRepository
import pt.isel.lei.pdm.droidmentor.services.fake.InMemoryConversationRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ChatHistoryViewModelTests {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = InMemoryConversationRepository() // começa com as conversas "1" e "2"
    private val active = InMemoryActiveConversationRepository()
    // lazy: o VM só é criado dentro do teste, depois de a regra trocar o Dispatchers.Main.
    // Criado antes, o viewModelScope ficava sem Main e corria noutra thread.
    private val vm by lazy { ChatHistoryViewModel(repository, active) }

    @Test
    fun `delete removes the conversation from the repository`() = runTest {
        vm.delete("1")
        advanceUntilIdle()

        assertNull(repository.conversation("1").first())
        assertEquals(listOf("2"), repository.conversations.first().map { it.id })
    }

    @Test
    fun `the history list reflects the deletion`() = runTest {
        // WhileSubscribed: precisa de um observador. Unconfined: subscreve já (padrão do DemoGameVault)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.conversations.collect {} }
        assertEquals(listOf("1", "2"), vm.conversations.value.map { it.id })

        vm.delete("1")
        advanceUntilIdle()

        assertEquals(listOf("2"), vm.conversations.value.map { it.id })
    }

    @Test
    fun `deleting the active conversation clears the active record`() = runTest {
        active.set("1")

        vm.delete("1")
        advanceUntilIdle()

        assertNull(active.activeConversationId.first())
    }

    @Test
    fun `deleting another conversation keeps the active record`() = runTest {
        active.set("2")

        vm.delete("1")
        advanceUntilIdle()

        assertEquals("2", active.activeConversationId.first())
    }

    @Test
    fun `deleting a conversation that does not exist changes nothing`() = runTest {
        vm.delete("nao-existe")
        advanceUntilIdle()

        assertEquals(listOf("1", "2"), repository.conversations.first().map { it.id })
    }
}
