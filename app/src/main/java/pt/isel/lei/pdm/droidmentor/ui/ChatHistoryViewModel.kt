package pt.isel.lei.pdm.droidmentor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pt.isel.lei.pdm.droidmentor.domain.Conversation
import pt.isel.lei.pdm.droidmentor.services.ActiveConversationRepository
import pt.isel.lei.pdm.droidmentor.services.ConversationRepository

class ChatHistoryViewModel(
    private val repository: ConversationRepository,
    private val activeConversation: ActiveConversationRepository,
) : ViewModel() {

    // Lista de conversas: atualiza-se sempre que o repositório muda
    val conversations: StateFlow<List<Conversation>> =
        repository.conversations.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000), // só lê enquanto o ecrã observa
            initialValue = emptyList(),
        )

    fun delete(id: String) {
        viewModelScope.launch {
            repository.delete(id) // a lista atualiza-se sozinha pelo Flow
            // Se era a conversa ativa, o registo deixa de apontar para uma conversa apagada
            if (activeConversation.activeConversationId.first() == id) activeConversation.clear()
        }
    }
}
