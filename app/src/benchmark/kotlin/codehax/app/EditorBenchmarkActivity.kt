package codehax.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import codehax.design.CodeHaxTheme
import codehax.editor.CodeEditor

/** The editor alone, holding as many lines as the `lines` extra asks for. Only in the benchmark build. */
class EditorBenchmarkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val code = program(intent.getIntExtra("lines", 30))
        setContent {
            CodeHaxTheme {
                var value by remember { mutableStateOf(TextFieldValue(code)) }
                CodeEditor(value, { value = it }, "code", Modifier.fillMaxSize().safeDrawingPadding().imePadding())
            }
        }
    }
}

// Every kind of thing the highlighter colours, repeated.
private fun program(lines: Int): String {
    val block =
        listOf(
            "# Adds up the signals that are strong enough.",
            "func total(signals, limit)",
            "  let sum = 0",
            "  for signal in signals do",
            "    if signal > limit and signal != 42 then",
            "      sum = sum + signal",
            "    end",
            "  end",
            "  print(\"Total:\", sum)",
            "  return sum",
        )
    return List(lines) { block[it % block.size] }.joinToString("\n")
}
