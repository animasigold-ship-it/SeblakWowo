package com.seblakwowo.kasir

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("seblak_wowo_local", MODE_PRIVATE) }
    private val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
    private lateinit var body: LinearLayout
    private var cart = mutableListOf<Pair<String, Int>>()
    private var total = 0
    private val REQUEST_BACKUP_EXPORT = 4101
    private val REQUEST_BACKUP_IMPORT = 4102

    private fun money(v: Int) = "Rp${nf.format(v)}"
    private fun menus(): JSONArray = try { JSONArray(prefs.getString("menus", "[]")) } catch (_: Exception) { JSONArray() }
    private fun records(key: String): JSONArray = try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }
    private fun save(key: String, arr: JSONArray) { prefs.edit().putString(key, arr.toString()).apply() }
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun base(title: String) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFFFF8F0.toInt()) }
        val header = TextView(this).apply {
            text = "🍜  SEBLAK WOWO\n$title"; textSize = 21f; setTextColor(0xFFFFFFFF.toInt())
            setPadding(18, 20, 18, 20); setBackgroundColor(0xFF9E2424.toInt())
        }
        root.addView(header)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(4, 6, 4, 6); setBackgroundColor(0xFFFFE2C6.toInt()) }
        listOf("Kasir" to ::showCashier, "Menu" to ::showMenus, "Modal" to ::showExpenses, "Laporan" to ::showReport).forEach { (label, action) ->
            val b = Button(this).apply { text = label; textSize = 11f; setOnClickListener { action() } }
            nav.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav)
        val scroll = ScrollView(this)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 24) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun label(t: String, size: Float = 17f) {
        body.addView(TextView(this).apply { text = t; textSize = size; setTextColor(0xFF35251D.toInt()); setPadding(2, 12, 2, 8) })
    }
    private fun button(t: String, action: () -> Unit) {
        body.addView(Button(this).apply { text = t; setOnClickListener { action() } })
    }
    private fun field(hint: String): EditText {
        val e = EditText(this).apply { this.hint = hint; textSize = 16f }
        body.addView(e); return e
    }
    private fun showHome() = showCashier()

    private fun showCashier() {
        base("KASIR")
        label("Pilih paket menu")
        val m = menus()
        if (m.length() == 0) label("Belum ada menu. Tambahkan nama paket dan harga melalui menu MENU.")
        for (i in 0 until m.length()) {
            val o = m.getJSONObject(i)
            button("${o.optString("name")}  •  ${money(o.optInt("price"))}") {
                val idx = cart.indexOfFirst { it.first == o.optString("name") }
                if (idx >= 0) cart[idx] = cart[idx].first to (cart[idx].second + 1)
                else cart.add(o.optString("name") to 1)
                showCashier()
            }
        }
        label("Keranjang")
        if (cart.isEmpty()) label("Belum ada pesanan.")
        total = 0
        cart.forEachIndexed { index, item ->
            val price = findPrice(item.first)
            total += price * item.second
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply { text = "${item.first} x${item.second}"; textSize = 15f }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Button(this).apply { text = "−"; setOnClickListener {
                if (cart[index].second <= 1) cart.removeAt(index) else cart[index] = cart[index].first to (cart[index].second - 1)
                showCashier()
            }})
            row.addView(Button(this).apply { text = "+"; setOnClickListener { cart[index] = cart[index].first to (cart[index].second + 1); showCashier() }})
            body.addView(row)
        }
        label("Total: ${money(total)}", 20f)
        val paid = field("Uang diterima (angka)")
        button("SIMPAN TRANSAKSI") {
            val pay = paid.text.toString().toIntOrNull() ?: 0
            if (cart.isEmpty()) { toast("Keranjang masih kosong"); return@button }
            if (pay < total) { toast("Uang pembayaran kurang"); return@button }
            val arr = records("sales")
            val obj = JSONObject().put("date", today()).put("time", System.currentTimeMillis()).put("total", total).put("paid", pay).put("change", pay-total)
            val items = JSONArray()
            cart.forEach { items.put(JSONObject().put("name", it.first).put("qty", it.second).put("price", findPrice(it.first))) }
            obj.put("items", items); arr.put(obj); save("sales", arr)
            toast("Transaksi tersimpan • Kembalian ${money(pay-total)}")
            cart.clear(); showCashier()
        }
    }

    private fun findPrice(name: String): Int {
        val m = menus()
        for (i in 0 until m.length()) if (m.getJSONObject(i).optString("name") == name) return m.getJSONObject(i).optInt("price")
        return 0
    }

    private fun showMenus() {
        base("DAFTAR MENU")
        label("Tambah paket seblak")
        val name = field("Nama paket")
        val price = field("Harga (angka)")
        button("SIMPAN MENU") {
            val n = name.text.toString().trim(); val p = price.text.toString().toIntOrNull()
            if (n.isEmpty() || p == null || p <= 0) { toast("Isi nama dan harga dengan benar"); return@button }
            val a = menus(); a.put(JSONObject().put("name", n).put("price", p)); save("menus", a)
            toast("Menu ditambahkan"); showMenus()
        }
        label("Menu tersimpan")
        val a = menus()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply { text = "${o.optString("name")}\n${money(o.optInt("price"))}"; textSize = 15f }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Button(this).apply { text = "Edit"; setOnClickListener { editMenu(i) } })
            row.addView(Button(this).apply { text = "Hapus"; setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setMessage("Hapus menu ini?").setNegativeButton("Batal", null).setPositiveButton("Hapus") { _, _ ->
                    val x = menus(); val out = JSONArray(); for (j in 0 until x.length()) if (j != i) out.put(x.get(j)); save("menus", out); showMenus()
                }.show()
            }})
            body.addView(row)
        }
    }

    private fun editMenu(index: Int) {
        val o = menus().getJSONObject(index)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 5, 20, 5) }
        val n = EditText(this).apply { setText(o.optString("name")); hint = "Nama menu" }
        val p = EditText(this).apply { setText(o.optInt("price").toString()); hint = "Harga"; inputType = 2 }
        box.addView(n); box.addView(p)
        AlertDialog.Builder(this).setTitle("Ubah menu").setView(box).setNegativeButton("Batal", null).setPositiveButton("Simpan") { _, _ ->
            val price = p.text.toString().toIntOrNull() ?: 0
            if (n.text.toString().isNotBlank() && price > 0) {
                val a = menus(); a.getJSONObject(index).put("name", n.text.toString()).put("price", price); save("menus", a); showMenus()
            } else toast("Nama dan harga tidak valid")
        }.show()
    }

    private fun showExpenses() {
        base("MODAL & PENGELUARAN")
        label("Catat belanja bahan / biaya")
        val desc = field("Keterangan, contoh: belanja kerupuk")
        val amount = field("Jumlah rupiah (angka)")
        button("SIMPAN PENGELUARAN") {
            val d = desc.text.toString().trim(); val v = amount.text.toString().toIntOrNull()
            if (d.isEmpty() || v == null || v <= 0) { toast("Isi keterangan dan jumlah dengan benar"); return@button }
            val a = records("expenses"); a.put(JSONObject().put("date", today()).put("desc", d).put("amount", v)); save("expenses", a)
            toast("Pengeluaran tersimpan"); showExpenses()
        }
        label("Riwayat pengeluaran")
        val a = records("expenses")
        for (i in a.length()-1 downTo 0) {
            val o = a.getJSONObject(i)
            label("${o.optString("date")} • ${o.optString("desc")} • ${money(o.optInt("amount"))}", 14f)
        }
    }

    private fun showReport() {
        base("LAPORAN")
        val sales = records("sales"); val expenses = records("expenses")
        var daily = 0; var monthly = 0; var count = 0
        val month = today().substring(0, 7)
        for (i in 0 until sales.length()) {
            val o = sales.getJSONObject(i); val d = o.optString("date"); val v = o.optInt("total")
            if (d == today()) daily += v
            if (d.startsWith(month)) monthly += v
            count++
        }
        var expToday = 0; var expMonth = 0
        for (i in 0 until expenses.length()) {
            val o = expenses.getJSONObject(i); val d = o.optString("date"); val v = o.optInt("amount")
            if (d == today()) expToday += v
            if (d.startsWith(month)) expMonth += v
        }
        label("PENJUALAN HARI INI", 18f); label(money(daily), 25f)
        label("PENGELUARAN HARI INI"); label(money(expToday), 22f)
        label("SISA SETELAH PENGELUARAN HARI INI"); label(money(daily-expToday), 22f)
        label("OMZET BULAN INI"); label(money(monthly), 22f)
        label("PENGELUARAN BULAN INI"); label(money(expMonth), 22f)
        label("SISA BULAN INI"); label(money(monthly-expMonth), 22f)
        label("Jumlah transaksi tersimpan: $count")
        label("Catatan: angka sisa adalah omzet dikurangi pengeluaran yang dicatat, bukan laba bersih akuntansi. Masukkan seluruh belanja bahan dan biaya agar hasil lebih mendekati.")
        button("RIWAYAT TRANSAKSI") { showHistory() }
        button("EKSPOR BACKUP DATA") { exportBackup() }
        button("PULIHKAN BACKUP DATA") { importBackup() }
    }

    private fun showHistory() {
        base("RIWAYAT TRANSAKSI")
        val a = records("sales")
        if (a.length() == 0) label("Belum ada transaksi.")
        for (i in a.length()-1 downTo 0) {
            val o = a.getJSONObject(i)
            label("${o.optString("date")} • ${money(o.optInt("total"))}\nDibayar ${money(o.optInt("paid"))} • Kembali ${money(o.optInt("change"))}", 15f)
        }
    }

    private fun exportBackup() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "backup_seblak_wowo_${today()}.json")
        }
        startActivityForResult(intent, REQUEST_BACKUP_EXPORT)
    }

    private fun importBackup() {
        AlertDialog.Builder(this)
            .setTitle("Pulihkan data")
            .setMessage("Data SEBLAK WOWO di HP ini akan diganti dengan isi file backup. Pastikan Anda memilih file backup yang benar.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Pilih file") { _, _ ->
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                }
                startActivityForResult(intent, REQUEST_BACKUP_IMPORT)
            }.show()
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        try {
            if (requestCode == REQUEST_BACKUP_EXPORT) {
                val root = JSONObject()
                    .put("app", "SEBLAK WOWO")
                    .put("backup_version", 1)
                    .put("created_at", System.currentTimeMillis())
                    .put("menus", menus())
                    .put("sales", records("sales"))
                    .put("expenses", records("expenses"))
                contentResolver.openOutputStream(uri)?.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
                    ?: throw Exception("File tidak dapat dibuat")
                toast("Backup berhasil disimpan")
            } else if (requestCode == REQUEST_BACKUP_IMPORT) {
                val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw Exception("File tidak dapat dibaca")
                val root = JSONObject(content)
                if (root.optString("app") != "SEBLAK WOWO" || root.optInt("backup_version") != 1) {
                    throw Exception("File bukan backup SEBLAK WOWO yang didukung")
                }
                val menuData = root.optJSONArray("menus") ?: throw Exception("Data menu tidak ditemukan")
                val salesData = root.optJSONArray("sales") ?: throw Exception("Data transaksi tidak ditemukan")
                val expenseData = root.optJSONArray("expenses") ?: throw Exception("Data pengeluaran tidak ditemukan")
                prefs.edit()
                    .putString("menus", menuData.toString())
                    .putString("sales", salesData.toString())
                    .putString("expenses", expenseData.toString())
                    .apply()
                cart.clear()
                toast("Data berhasil dipulihkan")
                showReport()
            }
        } catch (e: Exception) {
            toast("Gagal memproses backup: ${e.message ?: "file tidak valid"}")
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
