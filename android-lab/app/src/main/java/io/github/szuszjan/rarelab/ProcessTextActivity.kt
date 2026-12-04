package io.github.szuszjan.rarelab

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Obsługa Intent.ACTION_PROCESS_TEXT: pojawia się w menu zaznaczania tekstu w innych aplikacjach.
 * Tekst edytowalny -> zwracamy go odwróconego (zamienia zaznaczenie), tekst tylko do odczytu -> statystyki w toaście.
 */
class ProcessTextActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val readOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        if (!readOnly) {
            setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, text.reversed()))
        } else {
            val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            Toast.makeText(
                this,
                "Znaków: ${text.length}, słów: $words\nOdwrócone: ${text.reversed().take(80)}",
                Toast.LENGTH_LONG,
            ).show()
        }
        finish()
    }
}
