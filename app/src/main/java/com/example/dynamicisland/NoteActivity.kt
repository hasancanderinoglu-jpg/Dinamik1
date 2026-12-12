package com.example.dynamicisland

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Adadaki "Not al" düğmesinin açtığı küçük not penceresi. Notlar telefonda saklanır. */
class NoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("notes", MODE_PRIVATE)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxWidth()) {
                    NoteScreen(prefs, onDone = { finish() })
                }
            }
        }
    }
}

private const val SEP = "\u0001"

@Composable
private fun NoteScreen(prefs: SharedPreferences, onDone: () -> Unit) {
    var notes by remember {
        mutableStateOf(prefs.getString("all", "").orEmpty().split(SEP).filter { it.isNotBlank() })
    }
    var text by remember { mutableStateOf("") }

    fun save(list: List<String>) {
        notes = list
        prefs.edit().putString("all", list.joinToString(SEP)).apply()
    }

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Hızlı not", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Notunu yaz…") },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                if (text.isNotBlank()) {
                    save(listOf(text.trim()) + notes)
                    text = ""
                }
            }) { Text("Kaydet") }
            TextButton(onClick = onDone) { Text("Kapat") }
        }
        notes.forEachIndexed { i, note ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(note, Modifier.weight(1f))
                TextButton(onClick = { save(notes.filterIndexed { j, _ -> j != i }) }) { Text("Sil") }
            }
        }
    }
}
