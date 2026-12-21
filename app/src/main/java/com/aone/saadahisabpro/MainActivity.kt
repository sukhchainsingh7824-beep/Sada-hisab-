package com.aone.saadahisabpro

import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Teal = Color(0xFF087E75)
private val Green = Color(0xFF10A981)
private val Red = Color(0xFFE34B4B)
private val Blue = Color(0xFF3978D8)
private val Amber = Color(0xFFE7A11A)
private val Page = Color(0xFFF4F7F7)

data class LedgerEntry(
    val id: Long, val kind: String, val amount: Double,
    val note: String, val partner: String, val date: Long
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setApiKey("AIzaSyDiwva1KXHvvK27Ne6TyextbsPBjZR65lQ")
                    .setApplicationId("1:127769035082:web:162571e7ecd3ce2ec701b3")
                    .setProjectId("khata-book-9f493")
                    .setDatabaseUrl("https://khata-book-9f493-default-rtdb.firebaseio.com/")
                    .setStorageBucket("khata-book-9f493.firebasestorage.app")
                    .setGcmSenderId("127769035082")
                    .build()
                FirebaseApp.initializeApp(this, options)
            }
        } catch (_: Exception) { }
        setContent { SaadaHisabApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaadaHisabApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("saada_hisab", 0) }
    var records by remember { mutableStateOf(readRecords(prefs)) }
    val db = remember { getSaadaHisabRoot() }
    DisposableEffect(db) {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val txs = snapshot.child("txs")
                if (txs.exists()) {
                    val imported = txs.children.mapNotNull { item ->
                        val kind = when (item.child("type").getValue(String::class.java)) {
                            "income" -> "INCOME"
                            "expense" -> "EXPENSE"
                            "settle" -> "SETTLEMENT"
                            else -> null
                        } ?: return@mapNotNull null
                        val by = item.child("by").getValue(String::class.java).orEmpty()
                        val partner = when (by) { "A" -> "Sukhchain"; "B" -> "Hardev"; else -> by }
                        val localId = item.key?.hashCode()?.toLong() ?: System.currentTimeMillis()
                        prefs.edit().putString("firebase_tx_key_$localId", item.key).apply()
                        LedgerEntry(
                            localId,
                            kind,
                            item.child("amount").getValue(Double::class.java) ?: 0.0,
                            item.child("note").getValue(String::class.java).orEmpty(),
                            if (kind == "SETTLEMENT") partner else "",
                            item.child("date").getValue(Long::class.java) ?: 0L
                        )
                    }
                    records = imported
                    val json = JSONArray()
                    imported.forEach { e -> json.put(JSONObject().put("id", e.id).put("kind", e.kind).put("amount", e.amount).put("note", e.note).put("partner", e.partner).put("date", e.date)) }
                    prefs.edit().putString("records", json.toString()).apply()
                }
                listOf("khata", "trips", "complaints", "notifications", "locations", "pins").forEach { key ->
                    val raw = snapshot.child(key).value
                    prefs.edit().putString("firebase_$key", JSONObject.wrap(raw)?.toString() ?: "null").apply()
                }
            }
            override fun onCancelled(error: DatabaseError) { }
        }
        db?.addValueEventListener(listener)
        onDispose { if (db != null) db.removeEventListener(listener) }
    }
    val now = Calendar.getInstance()
    var month by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }
    var year by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }
    var page by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf("") }

    fun save(newRecords: List<LedgerEntry>) {
        records = newRecords
        val json = JSONArray()
        newRecords.forEach { e ->
            json.put(JSONObject().put("id", e.id).put("kind", e.kind).put("amount", e.amount)
                .put("note", e.note).put("partner", e.partner).put("date", e.date))
        }
        prefs.edit().putString("records", json.toString()).apply()
        newRecords.lastOrNull()?.let { e ->
            val key = e.id.toString()
            val type = when (e.kind) { "INCOME" -> "income"; "EXPENSE" -> "expense"; else -> "settle" }
            val by = when (e.partner) { "Sukhchain" -> "A"; "Hardev" -> "B"; else -> "A" }
            val payload = hashMapOf<String, Any>("type" to type, "amount" to e.amount, "note" to e.note, "by" to by, "date" to e.date)
            if (type == "settle") payload["payMode"] = "Cash"
            val remoteKey = prefs.getString("firebase_tx_key_$key", null) ?: key
            db?.child("txs")?.child(remoteKey)?.setValue(payload)
        }
    }

    val monthRecords = records.filter { isInMonth(it.date, month, year) }
    val income = monthRecords.filter { it.kind == "INCOME" }.sumOf { it.amount }
    val expense = monthRecords.filter { it.kind == "EXPENSE" }.sumOf { it.amount }
    val profit = income - expense
    val monthlyShare = profit / 2.0
    val priorS = balanceBefore(records, "Sukhchain", month, year)
    val priorH = balanceBefore(records, "Hardev", month, year)
    val paidS = monthRecords.filter { it.kind == "SETTLEMENT" && it.partner == "Sukhchain" }.sumOf { it.amount }
    val paidH = monthRecords.filter { it.kind == "SETTLEMENT" && it.partner == "Hardev" }.sumOf { it.amount }
    val dueS = priorS + monthlyShare - paidS
    val dueH = priorH + monthlyShare - paidH
    val label = monthLabel(month, year)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column {
                    Text("Saada Hisab Pro", fontWeight = FontWeight.Bold)
                    Text("AONE REFRIGERATION", fontSize = 11.sp, color = Color.White.copy(alpha = .8f))
                } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Teal, titleContentColor = Color.White)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(selected = page == 0, onClick = { page = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                NavigationBarItem(selected = page == 1, onClick = { page = 1 }, icon = { Icon(Icons.Default.AddCircle, null) }, label = { Text("Add") })
                NavigationBarItem(selected = page == 2, onClick = { page = 2 }, icon = { Icon(Icons.Default.History, null) }, label = { Text("History") })
                NavigationBarItem(selected = page == 3, onClick = { page = 3 }, icon = { Icon(Icons.Default.Build, null) }, label = { Text("Complaints") })
                NavigationBarItem(selected = page == 4, onClick = { page = 4 }, icon = { Icon(Icons.Default.AccountBalanceWallet, null) }, label = { Text("Khata") })
                NavigationBarItem(selected = page == 5, onClick = { page = 5 }, icon = { Icon(Icons.Default.DirectionsBike, null) }, label = { Text("Bike") })
            }
        },
        containerColor = Page
    ) { padding ->
        when (page) {
            3 -> BusinessModuleScreen(showKhata = false)
            4 -> BusinessModuleScreen(showKhata = true)
            5 -> BikePetrolScreen()
            0 -> LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Monthly Dashboard", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (month == 0) { month = 11; year-- } else month-- }) { Icon(Icons.Default.ChevronLeft, "Previous month") }
                            Text(label, fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = { if (month == 11) { month = 0; year++ } else month++ }) { Icon(Icons.Default.ChevronRight, "Next month") }
                        }
                    }
                }
                item { SummaryCard("MONTHLY PROFIT", profit, Teal, "Income minus expense for $label") }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard("Income", income, Green, Modifier.weight(1f))
                        MetricCard("Expense", expense, Red, Modifier.weight(1f))
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Partner Settlement", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            PartnerBalance("Sukhchain", monthlyShare, priorS, paidS, dueS, Teal)
                            HorizontalDivider(color = Page)
                            PartnerBalance("Hardev", monthlyShare, priorH, paidH, dueH, Blue)
                            Text("Unsettled balance carries into the next month. Previous transactions remain saved.", color = Color.Gray, fontSize = 11.sp)
                            Button(onClick = { dialog = "SETTLEMENT" }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Amber)) {
                                Text("Settle Now", color = Color.White)
                            }
                        }
                    }
                }
                item { Text("Quick Actions", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("Add Income", Green, Modifier.weight(1f)) { dialog = "INCOME" }
                        ActionButton("Add Expense", Red, Modifier.weight(1f)) { dialog = "EXPENSE" }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("Settlement", Amber, Modifier.weight(1f)) { dialog = "SETTLEMENT" }
                        ActionButton("Monthly History", Blue, Modifier.weight(1f)) { page = 2 }
                    }
                }
                item { Text("This Month Transactions", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                if (monthRecords.isEmpty()) item { EmptyState() }
                items(monthRecords.sortedByDescending { it.date }) { EntryCard(it) }
            }
            1 -> Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add Transaction", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                ActionButton("＋  Add Income", Green, Modifier.fillMaxWidth()) { dialog = "INCOME" }
                ActionButton("−  Add Expense", Red, Modifier.fillMaxWidth()) { dialog = "EXPENSE" }
                ActionButton("Partner Settlement", Amber, Modifier.fillMaxWidth()) { dialog = "SETTLEMENT" }
            }
            else -> {
                val historyRecords = records.filter { isInMonth(it.date, month, year) }
                    .sortedByDescending { it.date }
                val historyIncome = historyRecords.filter { it.kind == "INCOME" }.sumOf { it.amount }
                val historyExpense = historyRecords.filter { it.kind == "EXPENSE" }.sumOf { it.amount }
                LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
                    item {
                        Text("Monthly History", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Select any month to view its complete account", color = Color.Gray, fontSize = 12.sp)
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                IconButton(onClick = { if (month == 0) { month = 11; year-- } else month-- }) { Icon(Icons.Default.ChevronLeft, "Previous month") }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    Text("${historyRecords.size} transactions", color = Color.Gray, fontSize = 11.sp)
                                }
                                IconButton(onClick = {
                                    val today = Calendar.getInstance()
                                    if (year < today.get(Calendar.YEAR) || (year == today.get(Calendar.YEAR) && month < today.get(Calendar.MONTH))) {
                                        if (month == 11) { month = 0; year++ } else month++
                                    }
                                }) { Icon(Icons.Default.ChevronRight, "Next month") }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricCard("Income", historyIncome, Green, Modifier.weight(1f))
                            MetricCard("Expense", historyExpense, Red, Modifier.weight(1f))
                        }
                    }
                    item { SummaryCard("MONTHLY PROFIT", historyIncome - historyExpense, Teal, "Selected month: $label") }
                    item { Text("Transactions in $label", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    if (historyRecords.isEmpty()) item { EmptyState() }
                    items(historyRecords, key = { it.id }) { EntryCard(it) }
                }
            }
        }
    }

    if (dialog == "INCOME" || dialog == "EXPENSE") {
        TransactionDialog(dialog, onDismiss = { dialog = "" }) { amount, note ->
            val e = LedgerEntry(System.currentTimeMillis(), dialog, amount, note, "", System.currentTimeMillis())
            save(records + e); dialog = ""
        }
    }
    if (dialog == "SETTLEMENT") {
        SettlementDialog(onDismiss = { dialog = "" }) { partner, amount, note ->
            val e = LedgerEntry(System.currentTimeMillis(), "SETTLEMENT", amount, note, partner, System.currentTimeMillis())
            save(records + e); dialog = ""
        }
    }
}

@Composable
private fun SummaryCard(title: String, amount: Double, color: Color, subtitle: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(inr(amount), color = color, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
    }
}
@Composable
private fun MetricCard(title: String, amount: Double, color: Color, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = Color.Gray, fontSize = 12.sp)
            Text(inr(amount), color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
@Composable
private fun PartnerBalance(name: String, share: Double, previous: Double, settled: Double, due: Double, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(name, color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        BalanceLine("This month share", share)
        BalanceLine("Settled this month", settled)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Outstanding balance", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold)
            Text(inr(due), color = color, fontWeight = FontWeight.ExtraBold)
        }
    }
}
@Composable
private fun BalanceLine(label: String, value: Double) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.Gray, fontSize = 12.sp)
        Text(inr(value), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
@Composable
private fun ActionButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = color), shape = RoundedCornerShape(12.dp)) {
        Text(label, fontSize = 12.sp)
    }
}
@Composable
private fun EntryCard(entry: LedgerEntry) {
    val color = when (entry.kind) { "INCOME" -> Green; "EXPENSE" -> Red; else -> Amber }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(when (entry.kind) { "INCOME" -> Icons.Default.TrendingUp; "EXPENSE" -> Icons.Default.TrendingDown; else -> Icons.Default.AccountBalanceWallet }, null, tint = color)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(entry.note.ifBlank { entry.kind }, fontWeight = FontWeight.SemiBold)
                Text(SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(entry.date)) + if (entry.partner.isNotBlank()) " • " + entry.partner else "", color = Color.Gray, fontSize = 11.sp)
            }
            Text((if (entry.kind == "EXPENSE") "−" else "+") + inr(entry.amount), color = color, fontWeight = FontWeight.Bold)
        }
    }
}
@Composable
private fun EmptyState() {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            Text("No transactions for this month", color = Color.Gray)
        }
    }
}
@Composable
private fun TransactionDialog(kind: String, onDismiss: () -> Unit, onSave: (Double, String) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kind == "INCOME") "Add Income" else "Add Expense") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount ₹") }, singleLine = true)
            OutlinedTextField(note, { note = it }, label = { Text("Description") }, singleLine = true)
        } },
        confirmButton = { TextButton(onClick = { val value = amount.toDoubleOrNull(); if (value != null && value > 0) onSave(value, note.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
@Composable
private fun SettlementDialog(onDismiss: () -> Unit, onSave: (String, Double, String) -> Unit) {
    var partner by remember { mutableStateOf("Sukhchain") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("Settlement payment") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Partner Settlement") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = partner == "Sukhchain", onClick = { partner = "Sukhchain" }, label = { Text("Sukhchain") })
                FilterChip(selected = partner == "Hardev", onClick = { partner = "Hardev" }, label = { Text("Hardev") })
            }
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount ₹") }, singleLine = true)
            OutlinedTextField(note, { note = it }, label = { Text("Note") }, singleLine = true)
        } },
        confirmButton = { TextButton(onClick = { val value = amount.toDoubleOrNull(); if (value != null && value > 0) onSave(partner, value, note) }) { Text("Save settlement") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
private fun isInMonth(timestamp: Long, month: Int, year: Int): Boolean {
    val c = Calendar.getInstance().apply { timeInMillis = timestamp }
    return c.get(Calendar.MONTH) == month && c.get(Calendar.YEAR) == year
}
private fun balanceBefore(records: List<LedgerEntry>, partner: String, month: Int, year: Int): Double {
    val old = records.filter {
        val c = Calendar.getInstance().apply { timeInMillis = it.date }
        c.get(Calendar.YEAR) < year || (c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) < month)
    }
    val oldProfit = old.filter { it.kind == "INCOME" }.sumOf { it.amount } - old.filter { it.kind == "EXPENSE" }.sumOf { it.amount }
    val oldShare = oldProfit / 2.0
    val oldPaid = old.filter { it.kind == "SETTLEMENT" && it.partner == partner }.sumOf { it.amount }
    return oldShare - oldPaid
}
private fun readRecords(prefs: android.content.SharedPreferences): List<LedgerEntry> = try {
    val array = JSONArray(prefs.getString("records", "[]"))
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        LedgerEntry(o.getLong("id"), o.getString("kind"), o.getDouble("amount"), o.optString("note"), o.optString("partner"), o.getLong("date"))
    }
} catch (_: Exception) { emptyList() }
private fun monthLabel(month: Int, year: Int): String {
    val c = Calendar.getInstance().apply { set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, 1) }
    return SimpleDateFormat("MMM yy", Locale.getDefault()).format(c.time)
}
private fun inr(value: Double): String = "₹" + String.format(Locale("en", "IN"), "%,.0f", value)

private fun getSaadaHisabRoot(): DatabaseReference? = try {
    val app = FirebaseApp.getInstance()
    FirebaseDatabase.getInstance(app, "https://khata-book-9f493-default-rtdb.firebaseio.com/")
        .reference.child("saada_hisab_v6")
        .child("9803234408_9877262675")
} catch (_: Exception) { null }
