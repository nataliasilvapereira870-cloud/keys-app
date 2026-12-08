package com.luksstore.keys

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private val db by lazy { FirebaseFirestore.getInstance() }
    private var keyListener: ListenerRegistration? = null
    private var btnListener: ListenerRegistration? = null
    private lateinit var keyList: LinearLayout
    private lateinit var btnList: LinearLayout

    private var campoScriptAtual: EditText? = null

    private val getShFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            try {
                val inputStream = contentResolver.openInputStream(it)
                val scriptContent = inputStream?.bufferedReader()?.use { reader -> reader.readText() }
                campoScriptAtual?.setText(scriptContent)
                Toast.makeText(this, "Script importado com sucesso!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Erro ao ler arquivo: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        FirebaseAuth.getInstance().signInAnonymously()

        keyList = findViewById(R.id.keyList)
        btnList = findViewById(R.id.btnList)
        findViewById<Button>(R.id.createKey).setOnClickListener { dialogCreateKey() }
        findViewById<Button>(R.id.addButton).setOnClickListener { dialogAddButton() }
        
        findViewById<Switch>(R.id.onlineSwitch).setOnClickListener { v ->
            db.collection("config").document("app")
                .set(mapOf("online" to (v as Switch).isChecked))
        }
        
        watchKeys()
        watchButtons()
    }

    private fun dialogCreateKey() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }
        val h = EditText(this).apply {
            hint = "Horas"; inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val m = EditText(this).apply {
            hint = "Minutos"; inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val preset = Spinner(this)
        preset.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Personalizado", "1 hora", "8 horas", "1 dia", "1 semana", "30 dias"))
        
        wrap.addView(TextView(this).apply { text = "Preset de duração" })
        wrap.addView(preset)
        wrap.addView(TextView(this).apply { text = "Horas / Minutos" })
        wrap.addView(h)
        wrap.addView(m)
        
        preset.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(p: AdapterView<*>?) {}
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val horas = listOf(0L, 1L, 8L, 24L, 168L, 720L)[pos]
                if (horas > 0) { h.setText(horas.toString()); m.setText("0") }
            }
        }
        
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Criar Key").setView(wrap)
            .setPositiveButton("Gerar") { _, _ ->
                val ms = (h.text.toString().toLongOrNull() ?: 0L) * 3600_000L +
                         (m.text.toString().toLongOrNull() ?: 0L) * 60_000L
                if (ms <= 0) { toast("Duração inválida"); return@setPositiveButton }
                
                val code = "LUKS-" + UUID.randomUUID().toString().take(4).uppercase() +
                           "-" + UUID.randomUUID().toString().take(4).uppercase()
                val now = System.currentTimeMillis()
                
                db.collection("keys").document(code)
                    .set(KeyEntry(code, ms, now, now + ms, "", false, false))
                    .addOnSuccessListener {
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Key Gerada", code)
                        clipboard.setPrimaryClip(clip)

                        androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle("Key Gerada e Copiada! ✅")
                            .setMessage("A Key já está na sua área de transferência.\n\n$code")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                    .addOnFailureListener { e ->
                        toast("Erro ao criar Key: ${e.message}")
                    }
            }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun dialogAddButton() {
        val v = layoutInflater.inflate(R.layout.dialog_button, null)
        val label = v.findViewById<EditText>(R.id.fLabel)
        val script = v.findViewById<EditText>(R.id.fScript)
        val backup = v.findViewById<EditText>(R.id.fBackup)
        val color = v.findViewById<Spinner>(R.id.fColor)
        
        campoScriptAtual = script 
        val btnImportSh = v.findViewById<Button>(R.id.btnImportSh)
        btnImportSh.setOnClickListener {
            getShFile.launch("*/*") 
        }

        color.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Amarelo", "Roxo", "Vermelho", "Verde", "Azul"))
            
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Novo Botão").setView(v)
            .setPositiveButton("Salvar") { _, _ ->
                val hex = when (color.selectedItemPosition) {
                    0 -> "#FFC107"; 1 -> "#A020F0"; 2 -> "#FF1744"; 3 -> "#00E676"; else -> "#2979FF"
                }
                val id = UUID.randomUUID().toString()
                db.collection("buttons").document(id).set(
                    AppButton(id, label.text.toString(), hex, script.text.toString(),
                        backup.text.toString(), System.currentTimeMillis().toInt()))
            }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun watchKeys() {
        keyListener = db.collection("keys").addSnapshotListener { snap, err ->
            if (err != null) { toast("Sem permissão: ${err.message}"); return@addSnapshotListener }
            keyList.removeAllViews()
            snap?.documents?.sortedByDescending { it.getLong("createdAt") ?: 0L }?.forEach { doc ->
                val k = doc.toObject(KeyEntry::class.java) ?: return@forEach
                val estado = when {
                    k.revoked -> "REVOGADA"
                    k.active -> "EM USO • ${k.deviceId.take(8)}"
                    else -> "LIVRE"
                }
                val row = TextView(this).apply {
                    text = "${k.code}\n$estado\n(Segure para copiar)"
                    setTextColor(when {
                        k.revoked -> 0xFFFF1744.toInt()
                        k.active -> 0xFF00E676.toInt()
                        else -> 0xFFA020F0.toInt()
                    })
                    setPadding(24, 24, 24, 24)
                }
                
                row.setOnLongClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Key Copiada", k.code)
                    clipboard.setPrimaryClip(clip)
                    toast("Key copiada: ${k.code}")
                    true
                }

                row.setOnClickListener { toggleRevoke(k) }
                keyList.addView(row)
            }
        }
    }

    private fun toggleRevoke(k: KeyEntry) {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(k.code)
            .setMessage("O que deseja fazer com esta Key?")
            .setPositiveButton("Revogar (Chutar)") { _, _ ->
                db.collection("keys").document(k.code)
                    .update("revoked", true, "active", false)
            }
            .setNeutralButton("Excluir de vez") { _, _ ->
                db.collection("keys").document(k.code).delete()
            }
            .setNegativeButton("Voltar", null).show()
    }

    private fun watchButtons() {
        btnListener = db.collection("buttons").addSnapshotListener { snap, _ ->
            btnList.removeAllViews()
            snap?.documents?.forEach { doc ->
                val b = doc.toObject(AppButton::class.java) ?: return@forEach
                val row = TextView(this).apply {
                    text = "▣ ${b.label}"
                    setTextColor(android.graphics.Color.parseColor(b.color))
                    setPadding(24, 24, 24, 24)
                }
                row.setOnClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle(b.label).setMessage(b.script)
                        .setPositiveButton("Excluir") { _, _ ->
                            db.collection("buttons").document(b.id).delete()
                        }
                        .setNegativeButton("Fechar", null).show()
                }
                btnList.addView(row)
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        keyListener?.remove(); btnListener?.remove(); super.onDestroy()
    }
}
