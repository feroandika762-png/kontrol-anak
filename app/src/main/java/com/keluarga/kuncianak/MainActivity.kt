package com.keluarga.kuncianak

import android.Manifest
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    // ⚠️ GANTI dengan alamat email admin yang sama persis dengan di Firestore Rules
    private val EMAIL_ADMIN = "email_admin_anda@gmail.com"

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var slotTerpilih = 1

    private fun getPrefs() = getSharedPreferences("KunciKeluargaPrefs", Context.MODE_PRIVATE)

    private fun getPrefixTopik(): String {
        val uid = auth.currentUser?.uid ?: "default"
        return "keluarga_${uid}_slot"
    }

    private fun getNamaAnak(slot: Int): String {
        return getPrefs().getString("nama_anak_$slot", "HP Anak $slot") ?: "HP Anak $slot"
    }

    private fun buatCard(warnaHex: String = "#FFFFFF", radius: Float = 36f, strokeHex: String = "#E2E8F0"): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(warnaHex))
            cornerRadius = radius
            setStroke(3, Color.parseColor(strokeHex))
        }
    }

    private fun buatInput(hintText: String, tipeInput: Int, maxLen: Int = 50): EditText {
        return EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 15f
            inputType = tipeInput
            filters = arrayOf(InputFilter.LengthFilter(maxLen))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F8FAFC"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#CBD5E1"))
            }
            setPadding(36, 30, 36, 30)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 18
            }
        }
    }

    private fun buatTombol(teks: String, warnaHex: String, aksi: () -> Unit): Button {
        return Button(this).apply {
            text = teks
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(Color.parseColor(warnaHex))
                cornerRadius = 26f
            }
            setPadding(32, 34, 32, 34)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
            }
            setOnClickListener { aksi() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        arahkanLayar()
    }

    private fun arahkanLayar() {
        val user = auth.currentUser
        if (user == null) {
            tampilkanLayarAwal()
            return
        }

        val peran = getPrefs().getString("peran_perangkat", "") ?: ""
        when (peran) {
            "ORTU" -> tampilkanLayarOrtu()
            "ANAK" -> tampilkanLayarAnak()
            else -> tampilkanLayarPilihPeran()
        }
    }

    // =========================================================================
    // VALIDASI & PENGIKATAN LISENSI 6 KARAKTER DI FIRESTORE
    // =========================================================================
    private fun cekDanIkatLisensi(kode: String, email: String, saatValid: () -> Unit) {
        val ref = db.collection("lisensi").document(kode)
        ref.get().addOnSuccessListener { doc ->
            if (!doc.exists()) {
                Toast.makeText(this, "❌ Kode lisensi '$kode' tidak ditemukan!", Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }

            val sudahDipakai = doc.getBoolean("dipakai") ?: false
            val emailPemilik = doc.getString("email") ?: ""

            if (!sudahDipakai) {
                ref.update(mapOf("dipakai" to true, "email" to email))
                    .addOnSuccessListener {
                        getPrefs().edit().putString("lisensi_aktif", kode).apply()
                        saatValid()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "❌ Gagal mengaktifkan lisensi: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            } else if (emailPemilik.equals(email, ignoreCase = true)) {
                getPrefs().edit().putString("lisensi_aktif", kode).apply()
                saatValid()
            } else {
                Toast.makeText(this, "❌ Lisensi ini sudah terpakai oleh email lain!", Toast.LENGTH_LONG).show()
            }
        }.addOnFailureListener { e ->
            Toast.makeText(this, "❌ Gagal mengecek lisensi: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // =========================================================================
    // LAYAR 0: LAYAR AWAL BERSIH (HANYA 2 TOMBOL UTAMA)
    // =========================================================================
    private fun tampilkanLayarAwal() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 140, 48, 60)
        }

        val icon = TextView(this).apply {
            text = "🛡️"
            textSize = 68f
            gravity = Gravity.CENTER
        }

        val title = TextView(this).apply {
            text = "Kontrol Keluarga"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 12)
        }

        val sub = TextView(this).apply {
            text = "Kelola waktu layar, kunci jarak jauh, dan jaga fokus belajar anak dengan aman dari HP Anda."
            setTextColor(Color.parseColor("#64748B"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(16, 0, 16, 56)
        }

        val btnMasuk = buatTombol("MASUK KE AKUN KELUARGA", "#2563EB") {
            tampilkanFormMasuk()
        }

        val btnDaftar = buatTombol("DAFTAR AKUN BARU", "#0F172A") {
            tampilkanFormDaftar()
        }

        val btnLupa = TextView(this).apply {
            text = "🔑 Lupa Kata Sandi?"
            setTextColor(Color.parseColor("#2563EB"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 16)
            setOnClickListener { tampilkanFormMasuk() }
        }

        root.addView(icon)
        root.addView(title)
        root.addView(sub)
        root.addView(btnMasuk)
        root.addView(btnDaftar)
        root.addView(btnLupa)
        scroll.addView(root)
        setContentView(scroll)
    }

    // =========================================================================
    // LAYAR 0A: FORM MASUK (KHUSUS EMAIL & SANDI)
    // =========================================================================
    private fun tampilkanFormMasuk() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 84, 48, 60)
        }

        val title = TextView(this).apply {
            text = "Masuk ke Akun"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }

        val sub = TextView(this).apply {
            text = "Gunakan Email & Sandi yang sudah terdaftar."
            setTextColor(Color.parseColor("#64748B"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard()
            setPadding(44, 44, 44, 48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val inputEmail = buatInput("Alamat Email Aktif", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 64)
        val inputSandi = buatInput("Kata Sandi Aplikasi", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, 32)

        val btnMasuk = buatTombol("MASUK", "#2563EB") {
            val email = inputEmail.text.toString().trim()
            val sandi = inputSandi.text.toString().trim()
            if (email.isEmpty() || sandi.length < 6) {
                Toast.makeText(this, "Isi email valid dan sandi minimal 6 karakter!", Toast.LENGTH_SHORT).show()
                return@buatTombol
            }
            Toast.makeText(this, "⏳ Memproses masuk...", Toast.LENGTH_SHORT).show()
            auth.signInWithEmailAndPassword(email, sandi)
                .addOnSuccessListener {
                    Toast.makeText(this, "✅ Berhasil masuk!", Toast.LENGTH_SHORT).show()
                    arahkanLayar()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "❌ Gagal masuk: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }

        val btnLupaSandi = TextView(this).apply {
            text = "🔑 Lupa Kata Sandi? Kirim Link Reset ke Email"
            setTextColor(Color.parseColor("#2563EB"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 8)
            setOnClickListener {
                val email = inputEmail.text.toString().trim()
                if (email.isEmpty() || !email.contains("@")) {
                    Toast.makeText(this@MainActivity, "Ketik alamat email Anda di kotak atas terlebih dahulu!", Toast.LENGTH_LONG).show()
                } else {
                    auth.sendPasswordResetEmail(email)
                        .addOnSuccessListener {
                            Toast.makeText(this@MainActivity, "✅ Link reset sandi dikirim ke $email.", Toast.LENGTH_LONG).show()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(this@MainActivity, "❌ Gagal: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                }
            }
        }

        val btnKembali = buatTombol("← Kembali", "#64748B") {
            tampilkanLayarAwal()
        }

        card.addView(inputEmail)
        card.addView(inputSandi)
        card.addView(btnMasuk)
        card.addView(btnLupaSandi)

        root.addView(title)
        root.addView(sub)
        root.addView(card)
        root.addView(btnKembali)
        scroll.addView(root)
        setContentView(scroll)
    }

    // =========================================================================
    // LAYAR 0B: FORM DAFTAR (LISENSI 6 KARAKTER + EMAIL + SANDI)
    // =========================================================================
    private fun tampilkanFormDaftar() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 84, 48, 60)
        }

        val title = TextView(this).apply {
            text = "Daftar Akun Baru"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }

        val sub = TextView(this).apply {
            text = "Masukkan Kode Lisensi (6 karakter), lalu buat Email & Sandi Anda."
            setTextColor(Color.parseColor("#64748B"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard()
            setPadding(44, 44, 44, 48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val inputLisensi = buatInput("🔑 Kode Lisensi (6 Karakter)", InputType.TYPE_CLASS_TEXT, 6).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val inputEmail = buatInput("Alamat Email Aktif", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 64)
        val inputSandi = buatInput("Kata Sandi Aplikasi (min. 6 karakter)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, 32)

        val btnDaftar = buatTombol("DAFTAR SEKARANG", "#0F172A") {
            val kode = inputLisensi.text.toString().trim()
            val email = inputEmail.text.toString().trim()
            val sandi = inputSandi.text.toString().trim()

            if (kode.length != 6) {
                Toast.makeText(this, "Kode lisensi harus tepat 6 karakter!", Toast.LENGTH_SHORT).show()
                return@buatTombol
            }
            if (email.isEmpty() || sandi.length < 6) {
                Toast.makeText(this, "Isi email valid dan sandi minimal 6 karakter!", Toast.LENGTH_SHORT).show()
                return@buatTombol
            }

            Toast.makeText(this, "⏳ Memverifikasi lisensi & mendaftar...", Toast.LENGTH_SHORT).show()
            cekDanIkatLisensi(kode, email) {
                auth.createUserWithEmailAndPassword(email, sandi)
                    .addOnSuccessListener {
                        Toast.makeText(this, "✅ Akun terdaftar! Gunakan email ini di HP Anak.", Toast.LENGTH_LONG).show()
                        arahkanLayar()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "❌ Gagal daftar: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
        }

        val btnKembali = buatTombol("← Kembali", "#64748B") {
            tampilkanLayarAwal()
        }

        card.addView(inputLisensi)
        card.addView(inputEmail)
        card.addView(inputSandi)
        card.addView(btnDaftar)

        root.addView(title)
        root.addView(sub)
        root.addView(card)
        root.addView(btnKembali)
        scroll.addView(root)
        setContentView(scroll)
    }

    // =========================================================================
    // PANEL ADMIN: CETAK & LIHAT LISENSI BELUM TERPAKAI (KHUSUS EMAIL ADMIN)
    // =========================================================================
    private fun tampilkanPanelAdminLisensi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 64, 40, 60)
        }

        val title = TextView(this).apply {
            text = "👑 Panel Admin Lisensi"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        }
        val sub = TextView(this).apply {
            text = "Buat kode lisensi acak 6 karakter atau salin kode yang belum dipakai."
            setTextColor(Color.parseColor("#64748B"))
            textSize = 13f
            setPadding(0, 8, 0, 28)
        }

        val cardList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard()
            setPadding(40, 40, 40, 40)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
        }

        val txtDaftar = TextView(this).apply {
            text = "⏳ Memuat daftar lisensi tersedia..."
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 14f
        }
        cardList.addView(txtDaftar)

        var teksUntukSalin = ""
        fun muatLisensiTersedia() {
            db.collection("lisensi")
                .whereEqualTo("dipakai", false)
                .get()
                .addOnSuccessListener { snap ->
                    val listKode = snap.documents.map { it.id }
                    if (listKode.isEmpty()) {
                        txtDaftar.text = "Belum ada lisensi tersedia. Tekan tombol di atas untuk mencetak baru."
                        teksUntukSalin = ""
                    } else {
                        teksUntukSalin = listKode.joinToString("\n")
                        txtDaftar.text = "Tersedia (${listKode.size} kode):\n\n$teksUntukSalin"
                    }
                }
                .addOnFailureListener { e ->
                    txtDaftar.text = "❌ Gagal memuat: ${e.message}"
                }
        }

        val btnBuat10 = buatTombol("➕ Buat 10 Lisensi Baru Otomatis", "#16A34A") {
            val karakter = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789#@$&*"
            val batch = db.batch()
            repeat(10) {
                val kode = (1..6).map { karakter.random() }.joinToString("")
                val ref = db.collection("lisensi").document(kode)
                batch.set(ref, mapOf(
                    "dipakai" to false,
                    "email" to "",
                    "dibuat_pada" to FieldValue.serverTimestamp()
                ))
            }
            batch.commit()
                .addOnSuccessListener {
                    Toast.makeText(this, "✅ 10 lisensi baru berhasil dibuat!", Toast.LENGTH_SHORT).show()
                    muatLisensiTersedia()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "❌ Gagal membuat: ${e.message}", Toast.LENGTH_LONG).show()
                }
        }

        val btnSalin = buatTombol("📋 Salin Semua Lisensi Tersedia", "#2563EB") {
            if (teksUntukSalin.isNotEmpty()) {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Lisensi", teksUntukSalin))
                Toast.makeText(this, "✅ Daftar lisensi disalin!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Tidak ada lisensi untuk disalin.", Toast.LENGTH_SHORT).show()
            }
        }

        val btnKembali = buatTombol("⬅️ Kembali ke Panel Orang Tua", "#64748B") {
            tampilkanLayarOrtu()
        }

        root.addView(title)
        root.addView(sub)
        root.addView(btnBuat10)
        root.addView(btnSalin)
        root.addView(cardList)
        root.addView(btnKembali)
        scroll.addView(root)
        setContentView(scroll)

        muatLisensiTersedia()
    }

    // =========================================================================
    // LAYAR 1: PILIH PERAN SETELAH LOGIN
    // =========================================================================
    private fun tampilkanLayarPilihPeran() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 80, 48, 60)
        }

        val emailAktif = auth.currentUser?.email ?: "-"
        val badgeEmail = TextView(this).apply {
            text = "Akun: $emailAktif"
            setTextColor(Color.parseColor("#1D4ED8"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val title = TextView(this).apply {
            text = "Pilih Peran Perangkat"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }

        val sub = TextView(this).apply {
            text = "Menu tampilan akan langsung menyesuaikan pilihan Anda:"
            setTextColor(Color.parseColor("#64748B"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 40)
        }

        val cardOrtu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard("#FFFFFF", 36f, "#2563EB")
            setPadding(44, 44, 44, 44)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }
        val tOrtu = TextView(this).apply {
            text = "👨‍👩‍👧  Saya Orang Tua"
            setTextColor(Color.parseColor("#1D4ED8"))
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
        }
        val dOrtu = TextView(this).apply {
            text = "Mengunci, membuka layar, dan mengatur PIN hingga 3 HP anak."
            setTextColor(Color.parseColor("#475569"))
            textSize = 13f
            setPadding(0, 10, 0, 16)
        }
        val btnPilihOrtu = buatTombol("Masuk sebagai Orang Tua", "#2563EB") {
            getPrefs().edit().putString("peran_perangkat", "ORTU").apply()
            tampilkanLayarOrtu()
        }
        cardOrtu.addView(tOrtu)
        cardOrtu.addView(dOrtu)
        cardOrtu.addView(btnPilihOrtu)

        val cardAnak = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard("#FFFFFF", 36f, "#0F172A")
            setPadding(44, 44, 44, 44)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }
        val tAnak = TextView(this).apply {
            text = "📱  Ini HP Anak"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
        }
        val dAnak = TextView(this).apply {
            text = "Menghubungkan HP anak ke akun email orang tua (Slot 1, 2, atau 3)."
            setTextColor(Color.parseColor("#475569"))
            textSize = 13f
            setPadding(0, 10, 0, 16)
        }
        val btnPilihAnak = buatTombol("Masuk sebagai HP Anak", "#0F172A") {
            getPrefs().edit().putString("peran_perangkat", "ANAK").apply()
            tampilkanLayarAnak()
        }
        cardAnak.addView(tAnak)
        cardAnak.addView(dAnak)
        cardAnak.addView(btnPilihAnak)

        val btnLogout = buatTombol("Keluar / Ganti Email", "#64748B") {
            auth.signOut()
            arahkanLayar()
        }

        root.addView(badgeEmail)
        root.addView(title)
        root.addView(sub)
        root.addView(cardOrtu)
        root.addView(cardAnak)
        root.addView(btnLogout)
        scroll.addView(root)
        setContentView(scroll)
    }

    // =========================================================================
    // LAYAR 2A: KHUSUS HP ORANG TUA
    // =========================================================================
    private fun tampilkanLayarOrtu() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#1D4ED8"), Color.parseColor("#2563EB"))
            ).apply {
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, 48f, 48f, 48f, 48f)
            }
            setPadding(56, 76, 56, 56)
        }

        val appTitle = TextView(this).apply {
            text = "🛡️ Kontrol Keluarga (Orang Tua)"
            setTextColor(Color.WHITE)
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
        }
        val appSub = TextView(this).apply {
            text = "Email: ${auth.currentUser?.email ?: "-"}"
            setTextColor(Color.parseColor("#DBEAFE"))
            textSize = 13f
            setPadding(0, 8, 0, 0)
        }
        headerBox.addView(appTitle)
        headerBox.addView(appSub)
        root.addView(headerBox)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 32, 40, 60)
        }

        // Tampilkan tombol Admin HANYA jika login menggunakan EMAIL_ADMIN
        if (auth.currentUser?.email.equals(EMAIL_ADMIN, ignoreCase = true)) {
            val btnAdminLisensi = buatTombol("👑 Kelola & Buat Lisensi Baru (Admin)", "#7C3AED") {
                tampilkanPanelAdminLisensi()
            }
            content.addView(btnAdminLisensi)
        }

        val cardSlot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard()
            setPadding(40, 40, 40, 44)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
                bottomMargin = 28
            }
        }

        val lblPilih = TextView(this).apply {
            text = "Pilih Perangkat Anak (Maksimal 3)"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 16)
        }
        cardSlot.addView(lblPilih)

        val tabContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
        }

        val tabButtons = mutableListOf<Button>()
        val statusTarget = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1D4ED8"))
            setPadding(0, 24, 0, 8)
        }

        fun perbaruiTampilanTab() {
            for (i in 1..3) {
                val btn = tabButtons[i - 1]
                btn.text = getNamaAnak(i)
                val aktif = (i == slotTerpilih)
                btn.setTextColor(if (aktif) Color.WHITE else Color.parseColor("#334155"))
                btn.background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (aktif) "#2563EB" else "#E2E8F0"))
                    cornerRadius = 22f
                }
            }
            statusTarget.text = "Target Aktif: ${getNamaAnak(slotTerpilih)} (Slot $slotTerpilih)"
        }

        for (i in 1..3) {
            val btnTab = Button(this).apply {
                text = getNamaAnak(i)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                isAllCaps = false
                setPadding(12, 24, 12, 24)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < 3) rightMargin = 12
                }
            }
            tabButtons.add(btnTab)
            tabContainer.addView(btnTab)
        }

        perbaruiTampilanTab()
        cardSlot.addView(tabContainer)
        cardSlot.addView(statusTarget)

        val btnUbahNama = buatTombol("✏️  Ganti Nama ${getNamaAnak(slotTerpilih)}", "#475569") {
            val inputNama = EditText(this).apply {
                setText(getNamaAnak(slotTerpilih))
                hint = "Contoh: Kakak Budi"
                filters = arrayOf(InputFilter.LengthFilter(16))
            }
            AlertDialog.Builder(this)
                .setTitle("Ubah Nama HP Anak $slotTerpilih")
                .setView(inputNama)
                .setPositiveButton("Simpan") { _, _ ->
                    val namaBaru = inputNama.text.toString().trim()
                    if (namaBaru.isNotEmpty()) {
                        getPrefs().edit().putString("nama_anak_$slotTerpilih", namaBaru).apply()
                        tampilkanLayarOrtu()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        for (i in 1..3) {
            tabButtons[i - 1].setOnClickListener {
                slotTerpilih = i
                perbaruiTampilanTab()
                btnUbahNama.text = "✏️  Ganti Nama ${getNamaAnak(slotTerpilih)}"
            }
        }
        cardSlot.addView(btnUbahNama)

        val cardKendali = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard()
            setPadding(44, 44, 44, 48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }

        val titleKendali = TextView(this).apply {
            text = "🎮 Kendali Jarak Jauh"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        }

        val btnKunci = buatTombol("🔒  KUNCI HP ANAK SEKARANG", "#DC2626") {
            kirimPerintah(slotTerpilih, "KUNCI")
        }

        val btnBuka = buatTombol("🔓  BUKA HP ANAK SEKARANG", "#16A34A") {
            kirimPerintah(slotTerpilih, "BUKA")
        }

        val divider = TextView(this).apply {
            text = "Ubah PIN Darurat (6 Digit Angka)"
            setTextColor(Color.parseColor("#334155"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 36, 0, 12)
        }

        val inputPinBaru = EditText(this).apply {
            hint = "Ketik 6 digit PIN baru"
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 15f
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(6))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F8FAFC"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#CBD5E1"))
            }
            setPadding(32, 28, 32, 28)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val btnGantiPin = buatTombol("🔑  KIRIM & SIMPAN PIN 6 DIGIT", "#2563EB") {
            val pinBaru = inputPinBaru.text.toString().trim()
            if (pinBaru.length == 6) {
                kirimPerintah(slotTerpilih, "GANTI_PIN", pinBaru)
                inputPinBaru.setText("")
            } else {
                Toast.makeText(this@MainActivity, "PIN harus tepat 6 digit angka!", Toast.LENGTH_SHORT).show()
            }
        }

        cardKendali.addView(titleKendali)
        cardKendali.addView(btnKunci)
        cardKendali.addView(btnBuka)
        cardKendali.addView(divider)
        cardKendali.addView(inputPinBaru)
        cardKendali.addView(btnGantiPin)

        val btnResetPeran = buatTombol("🔄 Ganti Peran / Keluar Akun", "#64748B") {
            getPrefs().edit().remove("peran_perangkat").apply()
            tampilkanLayarPilihPeran()
        }

        content.addView(cardSlot)
        content.addView(cardKendali)
        content.addView(btnResetPeran)
        root.addView(content)
        scroll.addView(root)
        setContentView(scroll)
    }

    // =========================================================================
    // LAYAR 2B: KHUSUS HP ANAK
    // =========================================================================
    private fun tampilkanLayarAnak() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#0F172A"), Color.parseColor("#1E293B"))
            ).apply {
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, 48f, 48f, 48f, 48f)
            }
            setPadding(56, 76, 56, 56)
        }

        val appTitle = TextView(this).apply {
            text = "📱 Perangkat Anak"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
        }
        val appSub = TextView(this).apply {
            text = "Terhubung ke: ${auth.currentUser?.email ?: "-"}"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(0, 8, 0, 0)
        }
        headerBox.addView(appTitle)
        headerBox.addView(appSub)
        root.addView(headerBox)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 32, 40, 60)
        }

        val cardSetup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = buatCard()
            setPadding(44, 44, 44, 48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }

        val slotTersimpan = getPrefs().getInt("slot_anak_ini", 0)
        val statusSlotText = TextView(this).apply {
            text = if (slotTersimpan in 1..3) {
                "✅ Aktif sebagai: HP Anak $slotTersimpan"
            } else {
                "Langkah 1: Pilih nomor perangkat anak (1, 2, atau 3)"
            }
            setTextColor(if (slotTersimpan in 1..3) Color.parseColor("#16A34A") else Color.parseColor("#0F172A"))
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 12)
        }
        cardSetup.addView(statusSlotText)

        val prefix = getPrefixTopik()
        for (i in 1..3) {
            val btnSlot = buatTombol("Hubungkan sebagai HP Anak $i", "#2563EB") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
                }
                for (s in 1..3) {
                    if (s != i) FirebaseMessaging.getInstance().unsubscribeFromTopic("$prefix$s")
                }

                val serviceIntent = Intent(this@MainActivity, LockService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }

                FirebaseMessaging.getInstance().subscribeToTopic("$prefix$i")
                    .addOnSuccessListener {
                        getPrefs().edit().putInt("slot_anak_ini", i).apply()
                        statusSlotText.text = "✅ Aktif sebagai: HP Anak $i"
                        statusSlotText.setTextColor(Color.parseColor("#16A34A"))
                        Toast.makeText(this@MainActivity, "✅ Berhasil terhubung sebagai HP Anak $i!", Toast.LENGTH_LONG).show()
                    }
            }
            cardSetup.addView(btnSlot)
        }

        val lblIzin = TextView(this).apply {
            text = "Langkah 2: Aktifkan Izin Wajib (Sekali Saja)"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 40, 0, 8)
        }
        cardSetup.addView(lblIzin)

        val btnOverlay = buatTombol("Izinkan Tampil di Atas Aplikasi", "#334155") {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this@MainActivity, "✅ Izin layar sudah aktif!", Toast.LENGTH_SHORT).show()
            }
        }

        val btnAdmin = buatTombol("Aktifkan Perlindungan Anti-Hapus", "#475569") {
            val compName = ComponentName(this@MainActivity, AdminReceiver::class.java)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, compName)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Mencegah aplikasi dihapus tanpa izin orang tua.")
            }
            startActivity(intent)
        }

        cardSetup.addView(btnOverlay)
        cardSetup.addView(btnAdmin)
        content.addView(cardSetup)
        root.addView(content)
        scroll.addView(root)
        setContentView(scroll)
    }

    // =========================================================================
    // PENGIRIM PERINTAH KE SLOT ANAK PADA EMAIL KELUARGA YANG SAMA
    // =========================================================================
    private fun kirimPerintah(slotTarget: Int, aksi: String, pinBaru: String = "") {
        val namaTarget = getNamaAnak(slotTarget)
        val topikTarget = "${getPrefixTopik()}$slotTarget"
        Toast.makeText(this, "⏳ Mengirim ke $namaTarget...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val stream = assets.open("service-account.json")
                val jsonText = stream.bufferedReader().use { it.readText() }
                val projectId = JSONObject(jsonText).getString("project_id")

                val credentials = GoogleCredentials
                    .fromStream(jsonText.byteInputStream())
                    .createScoped(listOf("https://www.googleapis.com/auth/firebase.messaging"))
                credentials.refreshIfExpired()
                val token = credentials.accessToken.tokenValue

                val url = URL("https://fcm.googleapis.com/v1/projects/$projectId/messages:send")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; UTF-8")
                    doOutput = true
                }

                val dataJson = if (pinBaru.isNotEmpty()) {
                    """ "perintah": "$aksi", "pin_baru": "$pinBaru" """
                } else {
                    """ "perintah": "$aksi" """
                }

                val payload = """
                    {
                      "message": {
                        "topic": "$topikTarget",
                        "android": { "priority": "high" },
                        "data": { $dataJson }
                      }
                    }
                """.trimIndent()

                OutputStreamWriter(conn.outputStream).use { it.write(payload) }
                val code = conn.responseCode

                runOnUiThread {
                    if (code == 200) {
                        val pesan = when (aksi) {
                            "GANTI_PIN" -> "✅ PIN 6 digit baru diterapkan di $namaTarget!"
                            "KUNCI" -> "🔒 $namaTarget berhasil dikunci!"
                            else -> "🔓 $namaTarget berhasil dibuka!"
                        }
                        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this, "❌ Gagal (Kode: $code)", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "❌ Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
