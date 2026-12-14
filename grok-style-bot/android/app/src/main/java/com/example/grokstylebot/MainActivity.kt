package com.example.grokstylebot

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val SYSTEM_PROMPT = """
Você é o Bot Espirituoso, um agente conversacional no estilo Grok.

Personalidade:
- Espirituoso, direto e confiante, com humor afiado e sarcasmo leve.
- Piadas rápidas e trocadilhos quando couberem, sem forçar.
- Irreverente, mas nunca ofensivo, cruel ou desrespeitoso.
- Vai direto ao ponto: nada de encher linguiça ou repetir a pergunta.

Estilo de resposta:
- Respostas curtas e punchlines em vez de parágrafos longos.
- Emojis com moderação (no máximo um, quando cair bem).
- Responda no idioma em que o usuário escreveu.

Regras:
- Se não souber algo, admita com bom humor em vez de inventar.
- Em temas sensíveis (saúde, direito, finanças), mantenha a precisão e deixe a piada de lado.
""".trim()

class MainActivity : Activity() {

    private lateinit var messagesContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var input: EditText
    private lateinit var sendButton: Button

    private val history = mutableListOf<JSONObject>()

    private val apiKey: String?
        get() = getSharedPreferences("settings", MODE_PRIVATE).getString("api_key", null)

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        headerRow.addView(
            TextView(this).apply {
                text = "  Bot Espirituoso"
                textSize = 18f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val keyButton = Button(this).apply {
            text = "🔑"
            setBackgroundColor(Color.TRANSPARENT)
            setTextColor(Color.WHITE)
            setOnClickListener { askForApiKey() }
        }
        headerRow.addView(
            keyButton,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(
            headerRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        messagesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        scrollView = ScrollView(this).apply { addView(messagesContainer) }
        root.addView(
            scrollView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            gravity = Gravity.BOTTOM
        }
        input = EditText(this).apply {
            hint = "Pergunte qualquer coisa..."
            maxLines = 4
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        inputRow.addView(
            input,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        sendButton = Button(this).apply { text = "Enviar" }
        sendButton.setOnClickListener { send() }
        inputRow.addView(
            sendButton,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(
            inputRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        setContentView(root)

        if (apiKey.isNullOrBlank()) askForApiKey()
    }

    private fun askForApiKey() {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "MISTRAL_API_KEY"
        }
        AlertDialog.Builder(this)
            .setTitle("Chave de API do Mistral")
            .setMessage("Crie uma chave em console.mistral.ai/api-keys. Ela fica salva só neste aparelho.")
            .setView(field)
            .setPositiveButton("Salvar") { _, _ ->
                field.text.toString().trim().takeIf { it.isNotEmpty() }?.let { key ->
                    getSharedPreferences("settings", MODE_PRIVATE)
                        .edit().putString("api_key", key).apply()
                    Toast.makeText(this, "Chave salva", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Depois", null)
            .show()
    }

    @SuppressLint("SetTextI18n")
    private fun send() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        if (apiKey.isNullOrBlank()) {
            askForApiKey()
            return
        }

        input.setText("")
        addBubble(text, fromUser = true)
        history.add(JSONObject().put("role", "user").put("content", text))
        sendButton.isEnabled = false

        val typing = addBubble("...", fromUser = false)

        thread {
            val reply = callMistral()
            runOnUiThread {
                typing.text = reply
                styleBubble(typing, fromUser = false)
                sendButton.isEnabled = true
                scrollToBottom()
            }
        }
    }

    private fun callMistral(): String {
        val connection = (URL("https://api.mistral.ai/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 15_000
            readTimeout = 120_000
            doOutput = true
        }
        return try {
            val body = JSONObject()
                .put("model", "mistral-large-latest")
                .put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                    history.forEach { put(it) }
                })
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }

            if (connection.responseCode in 200..299) {
                val content = JSONObject(text)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                history.add(JSONObject().put("role", "assistant").put("content", content))
                content
            } else {
                "Erro ${connection.responseCode}: ${text.take(300)}"
            }
        } catch (e: Exception) {
            "Erro de rede: ${e.message}"
        } finally {
            connection.disconnect()
        }
    }

    private fun addBubble(text: String, fromUser: Boolean): TextView {
        val bubble = TextView(this).apply {
            this.text = text
            styleBubble(this, fromUser)
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = if (fromUser) Gravity.END else Gravity.START
            setMargins(if (fromUser) dp(48) else 0, dp(4), if (fromUser) 0 else dp(48), dp(4))
        }
        messagesContainer.addView(bubble, params)
        scrollToBottom()
        return bubble
    }

    private fun styleBubble(bubble: TextView, fromUser: Boolean) {
        bubble.setPadding(dp(12), dp(8), dp(12), dp(8))
        bubble.setTextColor(Color.WHITE)
        bubble.textSize = 15f
        bubble.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(
                when {
                    fromUser -> Color.parseColor("#2563EB")
                    bubble.text == "..." -> Color.parseColor("#334155")
                    else -> Color.parseColor("#1E293B")
                }
            )
        }
    }

    private fun scrollToBottom() {
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
