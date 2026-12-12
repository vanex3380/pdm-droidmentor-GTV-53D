package pt.isel.lei.pdm.droidmentor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ChatHistoryScreen(
    vm: ChatHistoryViewModel,
    onNavigate: (Screen) -> Unit,
    onOpen: (String) -> Unit, // recebe o id da conversa
    onNewChat: () -> Unit,
) {
    // StateFlow -> estado do Compose (recompõe a cada mudança)
    val conversations by vm.conversations.collectAsStateWithLifecycle()

    // Conversa à espera de confirmação (só o id, para sobreviver à rotação)
    var toDeleteId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Barra de topo: voltar + título
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f).padding(top = 24.dp)) {
                Button(onClick = { onNavigate(Screen.TITLE) }, shape = CircleShape) {
                    Text(text = "⬅️", textAlign = TextAlign.Center)
                }
            }
            Box(
                modifier = Modifier.weight(6f).padding(top = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "Histórico", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
            Box(modifier = Modifier.weight(1f))
        }

        Button(
            onClick = onNewChat,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Text(text = "Nova conversa")
        }

        if (conversations.isEmpty())
            Text(text = "Ainda não há conversas", modifier = Modifier.padding(top = 24.dp))

        // Lazy: só compõe as linhas visíveis e faz scroll
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(conversations, key = { it.id }) { conversa -> // key: cada linha segue a sua conversa
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { onOpen(conversa.id) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = conversa.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { toDeleteId = conversa.id }) {
                        Text(text = "🗑️")
                    }
                }
            }
        }
    }

    // Confirmação antes de apagar: a ação não se pode desfazer
    val target = conversations.find { it.id == toDeleteId }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { toDeleteId = null },
            title = { Text("Apagar conversa") },
            text = { Text("A conversa \"${target.title}\" e todas as mensagens serão apagadas. Esta ação não pode ser desfeita.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.delete(target.id)
                        toDeleteId = null
                    }
                ) {
                    Text("Apagar")
                }
            },
            dismissButton = {
                TextButton(onClick = { toDeleteId = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}
