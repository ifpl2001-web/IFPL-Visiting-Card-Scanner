package com.ifpl.visitingcard

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.io.BufferedOutputStream

class MainActivity : AppCompatActivity() {
    private var frontUri: Uri? = null
    private var backUri: Uri? = null
    private lateinit var status: TextView
    private lateinit var frontStatus: TextView
    private lateinit var backStatus: TextView
    private lateinit var fields: Map<String, EditText>
    private val db by lazy { CardDb(this) }
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    private val pickFront = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        frontUri = uri; frontStatus.text = if (uri == null) "No front image selected" else "Front image selected"
    }
    private val pickBack = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        backUri = uri; backStatus.text = if (uri == null) "No back image selected (optional)" else "Back image selected"
    }
    private val createXlsx = registerForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) exportXlsx(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 24, 28, 24); setBackgroundColor(0xFFF5F6F8.toInt()) }
        val scroller = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,0,0,24) }
        val title = TextView(this).apply { text = "IFPL VISITING CARD SCANNER"; textSize = 22f; setTextColor(0xFFC62828.toInt()); gravity = Gravity.CENTER; setPadding(0,12,0,22) }
        content.addView(title)
        content.addView(label("Front image (required)"))
        content.addView(button("Choose front image") { pickFront.launch("image/*") })
        frontStatus = TextView(this).apply { text = "No front image selected"; textSize = 13f }; content.addView(frontStatus)
        content.addView(label("Back image (optional)"))
        content.addView(button("Choose back image") { pickBack.launch("image/*") })
        backStatus = TextView(this).apply { text = "No back image selected (optional)"; textSize = 13f }; content.addView(backStatus)
        content.addView(button("SCAN VISITING CARD") { scanCard() })
        status = TextView(this).apply { textSize = 14f; setPadding(0,12,0,12) }; content.addView(status)
        val names = listOf("Contact Person", "Designation", "Company Name", "Mobile Number", "Email", "Website", "Address", "City", "State", "Country", "Tagline")
        val map = linkedMapOf<String, EditText>()
        names.forEach { name -> content.addView(label(name)); val edit = EditText(this).apply { textSize = 15f; singleLine = false; minLines = 1; setPadding(12,4,12,4); setBackgroundColor(0xFFFFFFFF.toInt()) }; content.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 }); map[name] = edit }
        fields = map
        content.addView(button("SAVE CONTACT") { saveCard() })
        content.addView(button("EXPORT CONTACTS TO EXCEL (.XLSX)") { createXlsx.launch("IFPL_Visiting_Cards.xlsx") })
        content.addView(TextView(this).apply { text = "Saved contacts: ${db.count()}"; textSize = 13f; setPadding(0,16,0,0) })
        scroller.addView(content); root.addView(scroller); setContentView(root)
    }

    private fun label(s: String) = TextView(this).apply { text = s; textSize = 15f; setTextColor(0xFF222222.toInt()); setPadding(0,14,0,4) }
    private fun button(s: String, action: () -> Unit) = Button(this).apply { text = s; setTextColor(0xFFFFFFFF.toInt()); setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFC62828.toInt())); setOnClickListener { action() } }

    private fun scanCard() {
        val front = frontUri
        if (front == null) { status.text = "Please select the front image first."; return }
        status.text = "Scanning images offline…"
        val uris = listOfNotNull(front, backUri)
        val texts = mutableListOf<String>()
        fun next(index: Int) {
            if (index >= uris.size) {
                val parsed = CardParser.parse(texts.joinToString("\n"))
                parsed.forEach { (key, value) -> fields[key]?.setText(value) }
                status.text = "Scan complete. Please review the fields and save the contact."
                return
            }
            try {
                val image = InputImage.fromFilePath(this, uris[index])
                recognizer.process(image).addOnSuccessListener { result -> texts.add(result.text); next(index + 1) }
                    .addOnFailureListener { status.text = "OCR failed: ${it.localizedMessage}" }
            } catch (e: Exception) { status.text = "Could not open image: ${e.localizedMessage}" }
        }
        next(0)
    }

    private fun saveCard() {
        val data = fields.mapValues { it.value.text.toString().trim() }
        if (data.values.all { it.isBlank() }) { status.text = "Scan a card or enter contact details first."; return }
        db.insert(data, frontUri?.let { fileName(it) } ?: "", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
        status.text = "Contact saved on this phone. Total saved: ${db.count()}"
        fields.values.forEach { it.setText("") }; frontUri = null; backUri = null
        frontStatus.text = "No front image selected"
        backStatus.text = "No back image selected (optional)"
    }

    private fun fileName(uri: Uri): String {
        var name = "image"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) name = it.getString(0) }
        return name
    }

    private fun exportXlsx(uri: Uri) {
        val headers = listOf("Image File", "Contact Person", "Designation", "Company Name", "Mobile Number", "Email", "Website", "Address", "City", "State", "Country", "Tagline", "Scanned At")
        val rows = db.all()
        try {
            contentResolver.openOutputStream(uri)?.use { stream -> writeXlsx(stream, headers, rows) }
            status.text = "Excel workbook exported successfully."
        } catch (e: Exception) { status.text = "Export failed: ${e.localizedMessage}" }
    }
    private fun writeXlsx(output: java.io.OutputStream, headers: List<String>, rows: List<List<String>>) {
        val allRows = listOf(headers) + rows
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            entry("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
            entry("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            entry("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Visiting Cards" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            entry("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
            val sheet = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
            allRows.forEachIndexed { r, row ->
                sheet.append("<row r=\"").append(r + 1).append("\">")
                row.forEachIndexed { c, value ->
                    sheet.append("<c r=\"").append(columnName(c + 1)).append(r + 1).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                    sheet.append(xmlEscape(value)).append("</t></is></c>")
                }
                sheet.append("</row>")
            }
            sheet.append("</sheetData></worksheet>")
            entry("xl/worksheets/sheet1.xml", sheet.toString())
        }
    }
    private fun columnName(number: Int): String {
        var n = number; var name = ""
        while (n > 0) { val rem = (n - 1) % 26; name = ('A'.code + rem).toChar() + name; n = (n - 1) / 26 }
        return name
    }
    private fun xmlEscape(value: String) = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

}

private class CardDb(context: Context) : android.database.sqlite.SQLiteOpenHelper(context, "ifpl_cards.db", null, 1) {
    override fun onCreate(db: android.database.sqlite.SQLiteDatabase) {
        db.execSQL("CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT, image TEXT, person TEXT, designation TEXT, company TEXT, mobile TEXT, email TEXT, website TEXT, address TEXT, city TEXT, state TEXT, country TEXT, tagline TEXT, scanned TEXT)")
    }
    override fun onUpgrade(db: android.database.sqlite.SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun insert(d: Map<String,String>, image: String, scanned: String) {
        val v = ContentValues().apply {
            put("image", image); put("person", d["Contact Person"]); put("designation", d["Designation"]); put("company", d["Company Name"]); put("mobile", d["Mobile Number"]); put("email", d["Email"]); put("website", d["Website"]); put("address", d["Address"]); put("city", d["City"]); put("state", d["State"]); put("country", d["Country"]); put("tagline", d["Tagline"]); put("scanned", scanned)
        }; writableDatabase.insert("cards", null, v)
    }
    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM cards", null).use { it.moveToFirst(); it.getInt(0) }
    fun all(): List<List<String>> {
        val result = mutableListOf<List<String>>()
        readableDatabase.rawQuery("SELECT image,person,designation,company,mobile,email,website,address,city,state,country,tagline,scanned FROM cards ORDER BY id", null).use { c ->
            while (c.moveToNext()) result.add((0 until c.columnCount).map { c.getString(it) ?: "" })
        }; return result
    }
}
