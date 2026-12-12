package pt.isel.lei.pdm.droidmentor.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import pt.isel.lei.pdm.droidmentor.domain.Role

@Composable
fun ActiveChatScreen(
    vm: ActiveChatViewModel,
    onNavigate: (Screen) -> Unit,
) {
    // O ecrã desenha o estado do VM e reporta-lhe os eventos
    val state by vm.state.collectAsStateWithLifecycle()

    // Numa reescrita em curso, as mensagens a partir do corte já não contam
    val shown = state.cutAt?.let { state.messages.take(it) } ?: state.messages
    val bubbles = shown + listOfNotNull(state.pending)

    // Títulos do Markdown à escala de uma bolha de chat
    val typography = markdownTypography(
        h1 = MaterialTheme.typography.titleLarge,
        h2 = MaterialTheme.typography.titleMedium,
        h3 = MaterialTheme.typography.titleSmall,
    )

    // Scroll automático: sempre que aparece uma bolha nova, salta para ela (padrão do DemoGameVault)
    val listState = rememberLazyListState()
    LaunchedEffect(bubbles.size) {
        if (bubbles.isNotEmpty()) listState.scrollToItem(bubbles.lastIndex)
    }
    // Ao começar a editar, mostra a bolha em edição
    LaunchedEffect(state.editing?.index) {
        state.editing?.let { listState.scrollToItem(it.index) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onNavigate(Screen.CHAT_HISTORY) },
                modifier = Modifier.width(50.dp).padding(top = 24.dp),
                shape = CircleShape,
            ) {
                Text(text = "⬅️", textAlign = TextAlign.Center)
            }
            Text(
                text = state.title,
                modifier = Modifier.padding(top = 24.dp, start = 12.dp),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }

        // Lazy: só compõe as bolhas visíveis
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            itemsIndexed(bubbles) { index, msg ->
                val isUser = msg.role == Role.USER
                val isPending = msg === state.pending
                // Botões só aparecem quando não há envio nem outra edição em curso
                val canAct = !isPending && state.editing == null && state.status !is ChatStatus.Sending
                val editing = state.editing

                if (editing != null && editing.index == index) {
                    EditBubble(
                        text = editing.text,
                        onChange = vm::onEditChange,
                        onCancel = vm::cancelEdit,
                        onSubmit = vm::submitEdit,
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val bubble = Modifier
                            .weight(1f, fill = false) // a bolha encolhe para dar espaço ao botão
                            .alpha(if (isPending) 0.6f else 1f) // ainda não guardada
                            .background(
                                // modelo: cor do tema, para o Markdown ter contraste em modo claro e escuro
                                color = if (isUser) Color(0xFF2962FF) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(16.dp), // aguenta várias linhas
                            )
                            .padding(10.dp)

                        if (isUser) {
                            if (canAct)
                                IconButton(onClick = { vm.startEdit(index) }) { Text(text = "✏️") }
                            Text(text = msg.text, color = Color.White, modifier = bubble) // texto simples
                        } else {
                            Markdown(content = msg.text, typography = typography, modifier = bubble)
                            if (canAct)
                                IconButton(onClick = { vm.regenerate(index) }) { Text(text = "🔄") }
                        }
                    }
                }
            }
        }

        // Feedback do envio: depende do estado da máquina de estados
        when (val status = state.status) {
            ChatStatus.Idle -> {}
            ChatStatus.Sending -> SpinningGear(modifier = Modifier.padding(bottom = 8.dp))
            is ChatStatus.Error -> Text(
                text = status.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        // Durante a edição a caixa de baixo desaparece: escreve-se na própria bolha
        if (state.editing == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = state.input,
                    onValueChange = vm::onInputChange,
                    label = { Text("Mensagem") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                Button(
                    onClick = vm::send,
                    enabled = state.status !is ChatStatus.Sending, // não envia duas vezes
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Text(text = "Enviar", fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

// A bolha transformada em caixa de texto: cresce com o texto até 8 linhas
@Composable
private fun EditBubble(
    text: String,
    onChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.End,
    ) {
        TextField(
            value = text,
            onValueChange = onChange,
            label = { Text("A editar mensagem") },
            maxLines = 8, // sem singleLine: a altura acompanha o texto
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancelar") }
            Button(onClick = onSubmit, enabled = text.isNotBlank()) { Text("Reenviar") }
        }
    }
}

// Engrenagem a rodar enquanto o modelo responde
@Composable
private fun SpinningGear(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "gear")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart, // volta a 0° e continua a rodar
        ),
        label = "gearAngle",
    )
    Text(text = "⚙️", fontSize = 28.sp, modifier = modifier.rotate(angle))
}
