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
import com.google.android.material.tabs.TabLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private val db by lazy { FirebaseFirestore.getInstance() }
    private var keyListener: ListenerRegistration? = null
    private var btnListener: ListenerRegistration? = null
    private var menuListener: ListenerRegistration? = null
    private var updateListener: ListenerRegistration? = null
    
    private lateinit var keyList: LinearLayout
    private lateinit var btnList: LinearLayout
    private lateinit var menuList: LinearLayout
    private lateinit var updateList: LinearLayout

    private var campoScriptAtual: EditText? = null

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val emailAdmin = "storeluks2@gmail.com"
        val senhaAdmin = "LuksAdmin2025!" // <--- SUA SENHA AQUI

        FirebaseAuth.getInstance().signOut() // Limpa cache de login antigo
        FirebaseAuth.getInstance().signInWithEmailAndPassword(emailAdmin, senhaAdmin)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    iniciarPainel()
                } else {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Erro de Acesso")
                        .setMessage("Verifique a senha. Erro: ${task.exception?.message}")
                        .setPositiveButton("OK") { _, _ -> finish() }
                        .show()
                }
            }
    }

    private fun iniciarPainel() {
        keyList = findViewById(R.id.keyList)
        btnList = findViewById(R.id.btnList)
        menuList = findViewById(R.id.menuList)
        updateList = findViewById(R.id.updateList)

        val tabLayout = findViewById<TabLayout>(R.id.tabLayout)
        val tabKeys = findViewById<ScrollView>(R.id.tabKeys)
        val tabScripts = findViewById<ScrollView>(R.id.tabScripts)
        val tabMenu = findViewById<ScrollView>(R.id.tabMenu)

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> { tabKeys.visibility = View.VISIBLE; tabScripts.visibility = View.GONE; tabMenu.visibility = View.GONE }
                    1 -> { tabKeys.visibility = View.GONE; tabScripts.visibility = View.VISIBLE; tabMenu.visibility = View.GONE }
                    2 -> { tabKeys.visibility = View.GONE; tabScripts.visibility = View.GONE; tabMenu.visibility = View.VISIBLE }
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        findViewById<Button>(R.id.createKey).setOnClickListener { dialogCreateKey() }
        findViewById<Button>(R.id.addButton).setOnClickListener { dialogAddButton() }
        findViewById<Button>(R.id.btnAddMenu).setOnClickListener { dialogAddMenuItem() }
        findViewById<Button>(R.id.btnSendNotification).setOnClickListener { dialogSendNotification() }
        findViewById<Button>(R.id.btnSendUpdate).setOnClickListener { dialogSendUpdate() }
        findViewById<Button>(R.id.btnEditTexts).setOnClickListener { dialogEditTexts() }
        
        findViewById<Switch>(R.id.onlineSwitch).setOnClickListener { v ->
            db.collection("config").document("app").set(mapOf("online" to (v as Switch).isChecked))
        }
        
        watchKeys()
        watchButtons()
        watchMenu()
        watchUpdates()
    }

    private fun dialogEditTexts() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        
        db.collection("config").document("texts").get().addOnSuccessListener { doc ->
            val shareText = EditText(this).apply { hint = "Texto de Compartilhar (Use {CODE})"; setText(doc.getString("share_text") ?: "Oi! 😊 Tô usando a LUKS STORE e você pode resgatar meu código de convite: {CODE}.") }
            val iaWelcome = EditText(this).apply { hint = "Mensagem de Boas Vindas da IA"; setText(doc.getString("ia_welcome") ?: "Olá! Sou a LUKS IA. Como posso te ajudar hoje?") }
            val iaInvite = EditText(this).apply { hint = "Texto da IA sobre Convite"; setText(doc.getString("ia_invite") ?: "O Programa de Convites é a nossa forma de te recompensar!\n\n1. Copie seu código único.\n2. Envie para um amigo.\n3. Quando ele comprar e usar, você ganha 1 dia grátis!") }
            val iaDiscord = EditText(this).apply { hint = "Mensagem final da IA"; setText(doc.getString("ia_discord") ?: "Entre no nosso Discord para suporte humano e novidades!") }
            
            // CAMPO DO TERMO DE SERVIÇO
            val tosText = EditText(this).apply { 
                hint = "Termo de Serviço (O que o cliente aceita)"; 
                setText(doc.getString("tos_content") ?: "Ao baixar qualquer arquivo, você concorda que:\n\n1. O uso é de sua inteira responsabilidade.\n2. Não nos responsabilizamos por banimentos.\n3. O arquivo é para fins de teste e entretenimento.");
                minLines = 4; gravity = android.view.Gravity.TOP
            }
            
            wrap.addView(TextView(this).apply { text = "Texto de Compartilhar:"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(shareText)
            wrap.addView(TextView(this).apply { text = "IA - Boas Vindas:"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(iaWelcome)
            wrap.addView(TextView(this).apply { text = "IA - Explicação Convite:"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(iaInvite)
            wrap.addView(TextView(this).apply { text = "IA - Mensagem Discord:"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(iaDiscord)
            wrap.addView(TextView(this).apply { text = "Termo de Serviço (Downloads):"; setTextColor(android.graphics.Color.WHITE); setPadding(0, 16, 0, 0) }); wrap.addView(tosText)

            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Editar Textos do App").setView(ScrollView(this).apply { addView(wrap) })
                .setPositiveButton("Salvar") { _, _ ->
                    val data = mapOf(
                        "share_text" to shareText.text.toString(),
                        "ia_welcome" to iaWelcome.text.toString(),
                        "ia_invite" to iaInvite.text.toString(),
                        "ia_discord" to iaDiscord.text.toString(),
                        "tos_content" to tosText.text.toString()
                    )
                    db.collection("config").document("texts").set(data)
                    Toast.makeText(this, "Textos atualizados!", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("Cancelar", null).show()
        }
    }

    private fun dialogAddButton() {
        val v = layoutInflater.inflate(R.layout.dialog_button, null)
        val label = v.findViewById<EditText>(R.id.fLabel)
        val script = v.findViewById<EditText>(R.id.fScript)
        val backup = v.findViewById<EditText>(R.id.fBackup)
        val color = v.findViewById<Spinner>(R.id.fColor)
        
        val visibilitySpinner = Spinner(this)
        visibilitySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, 
            listOf("Apenas no Painel (Pós-Key)", "Tela Inicial (Livre)", "Tela Inicial (Bloqueado)"))
        
        val layoutContainer = v as LinearLayout
        layoutContainer.addView(TextView(this).apply { text = "Onde este botão vai aparecer?"; setTextColor(android.graphics.Color.WHITE); setPadding(0, 16, 0, 0) })
        layoutContainer.addView(visibilitySpinner)

        campoScriptAtual = script 
        v.findViewById<Button>(R.id.btnImportSh).setOnClickListener { getShFile.launch("*/*") }
        color.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Amarelo", "Roxo", "Vermelho", "Verde", "Azul"))
        
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Novo Botão").setView(v)
            .setPositiveButton("Salvar") { _, _ ->
                val hex = when (color.selectedItemPosition) { 0 -> "#FFC107"; 1 -> "#A020F0"; 2 -> "#FF1744"; 3 -> "#00E676"; else -> "#2979FF" }
                val id = UUID.randomUUID().toString()
                val visType = visibilitySpinner.selectedItemPosition
                
                db.collection("buttons").document(id).set(
                    AppButton(id, label.text.toString(), hex, script.text.toString(), backup.text.toString(), System.currentTimeMillis().toInt(), visType)
                )
            }.setNegativeButton("Cancelar", null).show()
    }
// --- FIM DA PARTE 1 ---
// --- INÍCIO DA PARTE 2 ---
    private fun dialogCreateKey() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val h = EditText(this).apply { hint = "Horas"; inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        val m = EditText(this).apply { hint = "Minutos"; inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        val deviceLimit = EditText(this).apply { hint = "Limite de Dispositivos (1 a 4)"; inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText("1") }
        val allowPrint = CheckBox(this).apply { text = "Permitir Print (Divulgação)"; setTextColor(android.graphics.Color.WHITE); isChecked = false }

        val preset = Spinner(this)
        preset.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Personalizado", "1 hora", "8 horas", "1 dia", "1 semana", "30 dias"))
        
        wrap.addView(TextView(this).apply { text = "Preset de duração"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(preset)
        wrap.addView(TextView(this).apply { text = "Horas / Minutos"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(h); wrap.addView(m)
        wrap.addView(TextView(this).apply { text = "Limite de Aparelhos (Padrão 1)"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(deviceLimit)
        wrap.addView(allowPrint)
        
        preset.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(p: AdapterView<*>?) {}
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val horas = listOf(0L, 1L, 8L, 24L, 168L, 720L)[pos]
                if (horas > 0) { h.setText(horas.toString()); m.setText("0") }
            }
        }
        
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Gerar Key VIP").setView(wrap)
            .setPositiveButton("Gerar") { _, _ ->
                val ms = (h.text.toString().toLongOrNull() ?: 0L) * 3600_000L + (m.text.toString().toLongOrNull() ?: 0L) * 60_000L
                if (ms <= 0) { Toast.makeText(this, "Duração inválida", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                val limit = deviceLimit.text.toString().toIntOrNull() ?: 1
                
                val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
                val random = java.util.Random()
                val block1 = (1..4).map { chars[random.nextInt(chars.length)] }.joinToString("")
                val block2 = (1..4).map { chars[random.nextInt(chars.length)] }.joinToString("")
                val code = "LUKS-VIP-$block1-$block2"
                val now = System.currentTimeMillis()
                
                db.collection("keys").document(code).set(
                    KeyEntry(code, ms, now, 0L, 0L, emptyList(), limit, false, false, allowPrint.isChecked)
                ).addOnSuccessListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Key Gerada", code))
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Key VIP Copiada! 👑").setMessage("$code\n\nLimite: $limit disp.\nDivulgação: ${allowPrint.isChecked}").setPositiveButton("OK", null).show()
                }.addOnFailureListener { e -> Toast.makeText(this, "Erro: ${e.message}", Toast.LENGTH_LONG).show() }
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun watchKeys() {
        keyListener = db.collection("keys").addSnapshotListener { snap, err ->
            if (err != null) return@addSnapshotListener
            keyList.removeAllViews()
            snap?.documents?.sortedByDescending { it.getLong("createdAt") ?: 0L }?.forEach { doc ->
                val k = doc.toObject(KeyEntry::class.java) ?: return@forEach
                val estado = when { k.revoked -> "REVOGADA"; k.activatedAt > 0L -> "EM USO • ${k.deviceIds.size}/${k.maxDevices} disp."; else -> "LIVRE (Não ativada)" }
                val divulg = if (k.allowScreenshots) "[DIVULGAÇÃO]" else ""
                val row = TextView(this).apply {
                    text = "${k.code} $divulg\n$estado\n(Segure para copiar)"
                    setTextColor(when { k.revoked -> 0xFFFF1744.toInt(); k.activatedAt > 0L -> 0xFF00E676.toInt(); else -> 0xFFA020F0.toInt() })
                    setPadding(24, 24, 24, 24)
                }
                row.setOnLongClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Key", k.code))
                    Toast.makeText(this, "Copiada!", Toast.LENGTH_SHORT).show(); true
                }
                row.setOnClickListener { 
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle(k.code)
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
                val row = TextView(this).apply { text = "▣ ${b.label}"; setTextColor(android.graphics.Color.parseColor(b.color)); setPadding(24, 24, 24, 24) }
                row.setOnClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle(b.label).setMessage(b.script)
                        .setPositiveButton("Excluir") { _, _ -> db.collection("buttons").document(b.id).delete() }
                        .setNegativeButton("Fechar", null).show()
                }
                btnList.addView(row)
            }
        }
    }

    private fun dialogSendUpdate() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val versionInput = EditText(this).apply { hint = "Nova Versão (Ex: 2.0)"; setText("2.0") }
        val urlInput = EditText(this).apply { hint = "Link direto do APK (.apk)" }
        val forceUpdate = CheckBox(this).apply { text = "Forçar Atualização"; setTextColor(android.graphics.Color.WHITE) }
        wrap.addView(TextView(this).apply { text = "Versão do App:"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(versionInput)
        wrap.addView(TextView(this).apply { text = "Link do APK:"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(urlInput); wrap.addView(forceUpdate)
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Enviar Atualização").setView(wrap)
            .setPositiveButton("Enviar") { _, _ ->
                val v = versionInput.text.toString(); val u = urlInput.text.toString()
                if (v.isNotEmpty() && u.isNotEmpty()) {
                    db.collection("updates").document(v).set(mapOf("version" to v, "url" to u, "force" to forceUpdate.isChecked, "date" to System.currentTimeMillis()))
                    Toast.makeText(this, "Atualização $v publicada!", Toast.LENGTH_SHORT).show()
                }
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun watchUpdates() {
        updateListener = db.collection("updates").addSnapshotListener { snap, _ ->
            updateList.removeAllViews()
            snap?.documents?.sortedByDescending { it.getLong("date") ?: 0L }?.forEach { doc ->
                val v = doc.getString("version") ?: "1.0"
                val row = TextView(this).apply { text = "🚀 Versão $v (Toque para excluir)"; setPadding(24, 24, 24, 24); setTextColor(0xFFFF9800.toInt()) }
                row.setOnClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Excluir Atualização").setMessage("Apagar versão $v?")
                        .setPositiveButton("Sim") { _, _ -> doc.reference.delete() }.setNegativeButton("Não", null).show()
                }
                updateList.addView(row)
            }
        }
    }

    private fun dialogSendNotification() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val msgInput = EditText(this).apply { hint = "Mensagem (Ex: Promoção!)" }
        val linkInput = EditText(this).apply { hint = "Link (Instagram, Discord, etc) - Opcional" }
        wrap.addView(msgInput); wrap.addView(TextView(this).apply { text = "Link ao clicar (Opcional):"; setTextColor(android.graphics.Color.WHITE) }); wrap.addView(linkInput)
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Nova Notificação").setView(wrap)
            .setPositiveButton("Enviar") { _, _ ->
                val msg = msgInput.text.toString(); val link = linkInput.text.toString()
                if (msg.isNotEmpty()) {
                    db.collection("config").document("notification").set(mapOf("active" to true, "message" to msg, "link" to link))
                    Toast.makeText(this, "Notificação enviada!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Desativar Banner") { _, _ -> db.collection("config").document("notification").set(mapOf("active" to false, "message" to "", "link" to "")) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun dialogAddMenuItem() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val title = EditText(this).apply { hint = "Título (Ex: ABAIXE O ANTHY BAN)" }
        val type = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Download de Arquivo", "Link Externo (Instagram/TikTok)", "Script Sh (Análise)", "Apenas Texto")) }
        val icon = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Download", "Suporte", "YouTube", "Instagram", "Discord", "TikTok", "Apenas Texto")) }
        val videoUrl = EditText(this).apply { hint = "Link do Vídeo (YouTube) - Opcional" }
        val actionUrl = EditText(this).apply { hint = "Link de Download/Ação (Ex: Drive)" }
        val scriptCode = EditText(this).apply { hint = "Cole o Código Sh aqui (se for Suporte)" }
        val description = EditText(this).apply { hint = "Descrição abaixo do vídeo" }
        
        wrap.addView(title)
        wrap.addView(TextView(this).apply { text = "Tipo de Ação:" }); wrap.addView(type)
        wrap.addView(TextView(this).apply { text = "Ícone visual:" }); wrap.addView(icon)
        wrap.addView(TextView(this).apply { text = "Link do Vídeo (YouTube):" }); wrap.addView(videoUrl)
        wrap.addView(TextView(this).apply { text = "Link de Download/Ação:" }); wrap.addView(actionUrl)
        wrap.addView(TextView(this).apply { text = "Código Sh:" }); wrap.addView(scriptCode)
        wrap.addView(TextView(this).apply { text = "Descrição:" }); wrap.addView(description)

        val scrollView = ScrollView(this).apply { addView(wrap) }
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Criar Nova Aba no Menu").setView(scrollView)
            .setPositiveButton("Salvar") { _, _ ->
                val t = type.selectedItemPosition
                val iconName = when(icon.selectedItemPosition) { 0 -> "Download"; 1 -> "Suporte"; 2 -> "YouTube"; 3 -> "Instagram"; 4 -> "Discord"; 5 -> "TikTok"; else -> "Apenas Texto" }
                val data = mapOf(
                    "title" to title.text.toString(),
                    "type" to when(t) { 0 -> "download"; 1 -> "link"; 2 -> "script"; else -> "text" },
                    "icon" to iconName,
                    "videoUrl" to videoUrl.text.toString(),
                    "actionUrl" to actionUrl.text.toString(),
                    "scriptCode" to scriptCode.text.toString(),
                    "description" to description.text.toString()
                )
                db.collection("menu_items").add(data)
                Toast.makeText(this, "Aba criada com sucesso!", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun watchMenu() {
        menuListener = db.collection("menu_items").addSnapshotListener { snap, _ ->
            menuList.removeAllViews()
            snap?.documents?.forEach { doc ->
                val title = doc.getString("title") ?: "Sem Nome"
                val icon = doc.getString("icon") ?: "Apenas Texto"
                val row = TextView(this).apply { text = "$icon - $title"; setPadding(24, 24, 24, 24); setTextColor(0xFF2979FF.toInt()) }
                row.setOnClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Excluir").setMessage("Apagar $title?")
                        .setPositiveButton("Sim") { _, _ -> doc.reference.delete() }.setNegativeButton("Não", null).show()
                }
                menuList.addView(row)
            }
        }
    }

    override fun onDestroy() {
        keyListener?.remove(); btnListener?.remove(); menuListener?.remove(); updateListener?.remove(); super.onDestroy()
    }
}
// --- FIM DA PARTE 2 ---
