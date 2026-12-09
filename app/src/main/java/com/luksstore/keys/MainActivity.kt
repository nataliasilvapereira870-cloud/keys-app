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
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private val db by lazy { FirebaseFirestore.getInstance() }
    private val storage by lazy { FirebaseStorage.getInstance() }
    
    private var keyListener: ListenerRegistration? = null
    private var btnListener: ListenerRegistration? = null
    private var menuListener: ListenerRegistration? = null
    
    private lateinit var keyList: LinearLayout
    private lateinit var btnList: LinearLayout
    private lateinit var menuList: LinearLayout

    private var campoScriptAtual: EditText? = null
    private var campoMenuContent: EditText? = null

    // Seletor de arquivo .sh (Para os botões de script)
    private val getShFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            try {
                val inputStream = contentResolver.openInputStream(it)
                var scriptContent = inputStream?.bufferedReader()?.use { reader -> reader.readText() }
                scriptContent = scriptContent?.replace("\r\n", "\n")?.replace("\r", "\n")
                campoScriptAtual?.setText(scriptContent)
                Toast.makeText(this, "Script importado!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(this, "Erro: ${e.message}", Toast.LENGTH_SHORT).show() }
        }
    }

    // Seletor de arquivo para Upload (KernelSU, Vídeo, etc)
    private val getUploadFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            Toast.makeText(this, "Fazendo upload... Aguarde", Toast.LENGTH_SHORT).show()
            val ref = storage.reference.child("uploads/${UUID.randomUUID()}_${System.currentTimeMillis()}")
            ref.putFile(it).addOnSuccessListener { taskSnapshot ->
                taskSnapshot.storage.downloadUrl.addOnSuccessListener { downloadUri ->
                    campoMenuContent?.setText(downloadUri.toString())
                    Toast.makeText(this, "Upload concluído! Link preenchido.", Toast.LENGTH_LONG).show()
                }
            }.addOnFailureListener { e ->
                Toast.makeText(this, "Erro no upload: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        FirebaseAuth.getInstance().signInAnonymously()

        keyList = findViewById(R.id.keyList)
        btnList = findViewById(R.id.btnList)
        menuList = findViewById(R.id.menuList)

        findViewById<Button>(R.id.createKey).setOnClickListener { dialogCreateKey() }
        findViewById<Button>(R.id.addButton).setOnClickListener { dialogAddButton() }
        findViewById<Button>(R.id.btnAddMenu).setOnClickListener { dialogAddMenuItem() }
        
        findViewById<Switch>(R.id.onlineSwitch).setOnClickListener { v ->
            db.collection("config").document("app").set(mapOf("online" to (v as Switch).isChecked))
        }
        
        watchKeys()
        watchButtons()
        watchMenu()
    }

    private fun dialogAddMenuItem() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val title = EditText(this).apply { hint = "Nome (Ex: Suporte, TikTok, Baixar KernelSU)" }
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, 
                listOf("Link Externo (TikTok/Insta)", "Download de Arquivo", "Script Sh", "Apenas Texto"))
        }
        val instruction = EditText(this).apply { hint = "Texto acima do botão (opcional)" }
        val content = EditText(this).apply { hint = "Link, URL do Arquivo ou Código Sh" }
        
        val btnUpload = Button(this).apply {
            text = "Fazer Upload de Arquivo p/ Firebase"
            setOnClickListener { 
                campoMenuContent = content
                getUploadFile.launch("*/*") 
            }
        }

        wrap.addView(title)
        wrap.addView(type)
        wrap.addView(instruction)
        wrap.addView(content)
        wrap.addView(btnUpload)

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Novo Item no Menu").setView(wrap)
            .setPositiveButton("Salvar") { _, _ ->
                val t = type.selectedItemPosition
                val data = mapOf(
                    "title" to title.text.toString(),
                    "type" to when(t) { 0 -> "link"; 1 -> "download"; 2 -> "script"; else -> "text" },
                    "instruction" to instruction.text.toString(),
                    "content" to content.text.toString()
                )
                db.collection("menu_items").add(data)
                Toast.makeText(this, "Item adicionado!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun dialogCreateKey() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }
        val h = EditText(this).apply { hint = "Horas"; inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        val m = EditText(this).apply { hint = "Minutos"; inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        val deviceLimit = EditText(this).apply { 
            hint = "Limite de Dispositivos (1 a 4)"; inputType = android.text.InputType.TYPE_CLASS_NUMBER 
            setText("1")
        }
        val preset = Spinner(this)
        preset.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Personalizado", "1 hora", "8 horas", "1 dia", "1 semana", "30 dias"))
        
        wrap.addView(TextView(this).apply { text = "Preset de duração" })
        wrap.addView(preset)
        wrap.addView(TextView(this).apply { text = "Horas / Minutos" })
        wrap.addView(h)
        wrap.addView(m)
        wrap.addView(TextView(this).apply { text = "Limite de Aparelhos (Padrão 1)" })
        wrap.addView(deviceLimit)
        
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
                if (ms <= 0) { Toast.makeText(this, "Duração inválida", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                
                val limit = deviceLimit.text.toString().toIntOrNull() ?: 1
                val code = "LUKS-" + UUID.randomUUID().toString().take(4).uppercase() +
                           "-" + UUID.randomUUID().toString().take(4).uppercase()
                val now = System.currentTimeMillis()
                
                db.collection("keys").document(code)
                    .set(KeyEntry(code, ms, now, 0L, 0L, emptyList(), limit, false, false))
                    .addOnSuccessListener {
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Key Gerada", code))
                        androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle("Key Copiada! ✅").setMessage("$code\n\nLimite: $limit aparelho(s)")
                            .setPositiveButton("OK", null).show()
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
        v.findViewById<Button>(R.id.btnImportSh).setOnClickListener { getShFile.launch("*/*") }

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
            if (err != null) return@addSnapshotListener
            keyList.removeAllViews()
            snap?.documents?.sortedByDescending { it.getLong("createdAt") ?: 0L }?.forEach { doc ->
                val k = doc.toObject(KeyEntry::class.java) ?: return@forEach
                val estado = when {
                    k.revoked -> "REVOGADA"
                    k.activatedAt > 0L -> "EM USO • ${k.deviceIds.size}/${k.maxDevices} disp."
                    else -> "LIVRE (Não ativada)"
                }
                val row = TextView(this).apply {
                    text = "${k.code}\n$estado\n(Segure para copiar)"
                    setTextColor(when {
                        k.revoked -> 0xFFFF1744.toInt()
                        k.activatedAt > 0L -> 0xFF00E676.toInt()
                        else -> 0xFFA020F0.toInt()
                    })
                    setPadding(24, 24, 24, 24)
                }
                row.setOnLongClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Key", k.code))
                    Toast.makeText(this, "Copiada!", Toast.LENGTH_SHORT).show()
                    true
                }
                row.setOnClickListener { 
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle(k.code)
                        .setPositiveButton("Revogar") { _, _ -> db.collection("keys").document(k.code).update("revoked", true) }
                        .setNeutralButton("Excluir") { _, _ -> db.collection("keys").document(k.code).delete() }
                        .setNegativeButton("Voltar", null).show()
                }
                keyList.addView(row)
            }
        }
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
                        .setPositiveButton("Excluir") { _, _ -> db.collection("buttons").document(b.id).delete() }
                        .setNegativeButton("Fechar", null).show()
                }
                btnList.addView(row)
            }
        }
    }

    private fun watchMenu() {
        menuListener = db.collection("menu_items").addSnapshotListener { snap, _ ->
            menuList.removeAllViews()
            snap?.documents?.forEach { doc ->
                val title = doc.getString("title") ?: "Sem Nome"
                val row = TextView(this).apply {
                    text = "📌 $title"
                    setPadding(24, 24, 24, 24)
                    setTextColor(0xFF2979FF.toInt())
                }
                row.setOnClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Excluir").setMessage("Apagar $title?")
                        .setPositiveButton("Sim") { _, _ -> doc.reference.delete() }
                        .setNegativeButton("Não", null).show()
                }
                menuList.addView(row)
            }
        }
    }

    override fun onDestroy() {
        keyListener?.remove(); btnListener?.remove(); menuListener?.remove(); super.onDestroy()
    }
}
