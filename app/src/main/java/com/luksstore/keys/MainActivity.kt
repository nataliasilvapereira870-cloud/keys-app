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
    private lateinit var menuList: LinearLayout // Nova lista para o menu

    private var campoScriptAtual: EditText? = null
    private var campoMenuContent: EditText? = null // Para o link ou upload

    // Seletor de arquivo .sh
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

    // Seletor de arquivo APK/ZIP/MP4 para upload (KernelSU, Vídeo, etc)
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
        // ATENÇÃO: Você precisa adicionar um LinearLayout com id "menuList" no seu XML activity_main
        // Se não tiver, adicione no activity_main.xml: <LinearLayout android:id="@+id/menuList" .../>
        menuList = findViewById(R.id.menuList) 

        findViewById<Button>(R.id.createKey).setOnClickListener { dialogCreateKey() }
        findViewById<Button>(R.id.addButton).setOnClickListener { dialogAddButton() }
        
        // NOVO BOTÃO PARA O MENU (Você pode criar no XML ou por código)
        val btnAddMenu = Button(this).apply {
            text = "Adicionar Item no Menu (Link/Download)"
            setOnClickListener { dialogAddMenuItem() }
        }
        // Adicionando o botão no topo da lista de menus, se o layout permitir
        // Se der erro, você precisa adicionar o botão manualmente no XML
        (findViewById<View>(android.R.id.content) as? android.view.ViewGroup)?.let {
            // Isso é só um fallback, o ideal é você adicionar no XML
        }
        
        findViewById<Switch>(R.id.onlineSwitch).setOnClickListener { v ->
            db.collection("config").document("app").set("online" to (v as Switch).isChecked)
        }
        
        watchKeys()
        watchButtons()
        watchMenu()
    }

    private fun dialogAddMenuItem() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val title = EditText(this).apply { hint = "Nome (Ex: Suporte, TikTok, KernelSU)" }
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Link Externo (TikTok/Insta)", "Download de Arquivo", "Script Sh", "Apenas Texto"))
        }
        val instruction = EditText(this).apply { hint = "Texto acima do botão (opcional)" }
        val content = EditText(this).apply { hint = "Link, Código Sh ou URL do Arquivo" }
        
        // Botão para fazer upload
        val btnUpload = Button(this).apply {
            text = "Fazer Upload de Arquivo (KernelSU, Vídeo...)"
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

    // ... (MANTENHA AS OUTRAS FUNÇÕES: dialogCreateKey, dialogAddButton, watchKeys, watchButtons, etc.) ...

    private fun watchMenu() {
        menuListener = db.collection("menu_items").addSnapshotListener { snap, _ ->
            menuList.removeAllViews()
            snap?.documents?.forEach { doc ->
                val title = doc.getString("title") ?: "Sem Nome"
                val row = TextView(this).apply {
                    text = "📌 $title"
                    setPadding(24, 24, 24, 24)
                    setTextColor(0xFFA020F0.toInt())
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

    // ... (mantenha o watchKeys e watchButtons iguais) ...
    private fun dialogCreateKey() { /* ... código anterior ... */ }
    private fun dialogAddButton() { /* ... código anterior ... */ }
    private fun watchKeys() { /* ... código anterior ... */ }
    private fun toggleRevoke(k: KeyEntry) { /* ... código anterior ... */ }
    private fun watchButtons() { /* ... código anterior ... */ }
}
