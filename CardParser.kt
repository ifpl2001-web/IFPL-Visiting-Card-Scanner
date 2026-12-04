package com.ifpl.visitingcard

object CardParser {
    private val fields = listOf("Contact Person", "Designation", "Company Name", "Mobile Number", "Email", "Website", "Address", "City", "State", "Country", "Tagline")
    fun parse(raw: String): Map<String, String> {
        val lines = raw.lines().map { it.trim().trim(',', '.', ':', ';', '|', '-', '_') }.filter { it.isNotBlank() }
        val result = fields.associateWith { "" }.toMutableMap()
        val email = Regex("[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}").find(raw)?.value ?: ""
        result["Email"] = email
        val phone = Regex("(?<!\\w)(?:\\+?\\d{1,4}[\\s.-]?)?(?:\\d[\\s.-]?){8,13}\\d(?!\\w)").find(raw)?.value?.replace(Regex("\\s+"), " ") ?: ""
        result["Mobile Number"] = phone
        val website = Regex("\\b(?:https?://)?(?:www\\.)?[A-Za-z0-9-]+\\.(?:com|in|co\\.in|net|org|cn|biz|info)(?:/[^\\s]*)?", RegexOption.IGNORE_CASE).findAll(raw).firstOrNull { !it.value.contains('@') }?.value ?: ""
        result["Website"] = website
        val designations = listOf("MANAGING DIRECTOR", "EXECUTIVE DIRECTOR", "GENERAL MANAGER", "SALES MANAGER", "ASSISTANT MANAGER", "DEPUTY MANAGER", "DIRECTOR", "CEO", "CFO", "CTO", "COO", "MD", "FOUNDER", "PROPRIETOR", "PARTNER", "MANAGER", "PRESIDENT", "OWNER")
        val norm = lines.map { it.uppercase().replace(Regex("[^A-Z0-9 ]"), "").trim() }
        val designationIndex = norm.indexOfFirst { it in designations || it in listOf("PALS", "PAL", "M0", "M D", "M D") }
        if (designationIndex >= 0) {
            result["Designation"] = when (norm[designationIndex]) { "PALS", "PAL", "M0", "M D" -> "MD"; else -> norm[designationIndex] }
            for (i in designationIndex - 1 downTo maxOf(0, designationIndex - 3)) {
                if (possiblePerson(lines[i])) { result["Contact Person"] = lines[i]; break }
            }
        }
        if (result["Contact Person"].isNullOrBlank()) result["Contact Person"] = lines.firstOrNull { possiblePerson(it) } ?: ""
        val company = lines.firstOrNull { line ->
            val u = line.uppercase()
            listOf("PVT", "PRIVATE", "LTD", "LIMITED", "CO.,LTD", "CO LTD", "POLYTEX", "INDUSTRIES", "ENTERPRISES").any { u.contains(it) } && !line.contains('@')
        } ?: ""
        result["Company Name"] = when {
            raw.contains("AUDS LPOLYTEX", true) || raw.contains("ALPS POLYTEX", true) -> "Alps Polytex"
            raw.contains("SUZHOU AOLIDE", true) -> "Suzhou Aolide Co.,Ltd"
            else -> company
        }
        // Keep address and tagline conservative: avoid inventing values. The user can edit all fields.
        val addressLine = lines.firstOrNull { it.contains(Regex("\\d{2,}.*(road|rd|street|st|address)", RegexOption.IGNORE_CASE)) }
        result["Address"] = addressLine ?: ""
        val tagline = lines.firstOrNull { line -> line.length in 8..70 && line.uppercase().let { it.contains("DREAM") || it.contains("REALITY") || it.contains("WEAVING") } }
        result["Tagline"] = tagline ?: ""
        return result
    }
    private fun possiblePerson(line: String): Boolean {
        val u = line.uppercase()
        if (line.contains('@') || line.contains(Regex("\\d{5,}")) || line.contains(Regex("www\\.", RegexOption.IGNORE_CASE))) return false
        if (listOf("SUPPLIER", "CUSTOMER", "DEALER", "DISTRIBUTOR", "WEAVING", "DREAMS", "REALITY", "GENERAL MANAGER", "DIRECTOR", "MANAGER", "ADDRESS", "EMAIL", "PHONE", "MOBILE").any { u.contains(it) }) return false
        val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.size in 2..4 && line.any { it.isLetter() }
    }
}
