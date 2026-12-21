package com.aone.saadahisabpro

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.EncodeHintType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.database.*

private data class ServiceComplaint(
    val id: String = "",
    val customer: String = "",
    val phone: String = "",
    val issue: String = "",
    val note: String = "",
    val bill: Double = 0.0,
    val paid: Double = 0.0,
    val status: String = "Pending",
    val createdAt: Long = System.currentTimeMillis()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessModuleScreen(showKhata: Boolean) {
    val root = remember {
        FirebaseDatabase.getInstance("https://khata-book-9f493-default-rtdb.firebaseio.com/")
            .reference.child("saada_hisab_v6").child("9803234408_9877262675")
    }
    var complaints by remember { mutableStateOf<List<ServiceComplaint>>(emptyList()) }
    var khata by remember { mutableStateOf<List<Pair<String, Map<String, Any>>>>(emptyList()) }
    var addOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ServiceComplaint?>(null) }
    var closeOpen by remember { mutableStateOf(false) }

    DisposableEffect(root, showKhata) {
        val path = if (showKhata) root.child("khata") else root.child("complaints")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (showKhata) {
                    khata = snapshot.children.mapNotNull { child ->
                        val map = child.value as? Map<String, Any> ?: return@mapNotNull null
                        (child.key ?: return@mapNotNull null) to map
                    }
                } else {
                    complaints = snapshot.children.mapNotNull { child ->
                        val m = child.value as? Map<String, Any> ?: return@mapNotNull null
                        ServiceComplaint(
                            child.key ?: "", m["customer"] as? String ?: "",
                            m["phone"] as? String ?: "", m["issue"] as? String ?: "",
                            m["note"] as? String ?: "", (m["bill"] as? Number)?.toDouble() ?: 0.0,
                            (m["paid"] as? Number)?.toDouble() ?: 0.0,
                            m["status"] as? String ?: "Pending",
                            (m["createdAt"] as? Number)?.toLong() ?: 0L
                        )
                    }.sortedByDescending { it.createdAt }
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        path.addValueEventListener(listener)
        onDispose { path.removeEventListener(listener) }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(if (showKhata) "Customer Udhar Khata" else "Complaint Register",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (!showKhata) {
            Button(onClick = { addOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("New Complaint")
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(complaints, key = { it.id }) { c ->
                    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(c.customer, fontWeight = FontWeight.Bold)
                            Text("${c.phone} • ${c.issue}")
                            if (c.note.isNotBlank()) Text("Note: ${c.note}", color = Color.Gray)
                            Text("Status: ${c.status}  |  Bill: ₹${c.bill.toInt()}  |  Paid: ₹${c.paid.toInt()}")
                            if (c.status != "Closed") {
                                Button(onClick = { selected = c; closeOpen = true }) {
                                    Text("Complete / Close Complaint")
                                }
                            } else Text("Closed", color = Color(0xFF15965A), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Text("Pending customer balances", color = Color.Gray)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(khata, key = { it.first }) { item ->
                    val m = item.second
                    val balance = (m["balance"] as? Number)?.toDouble() ?: 0.0
                    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(m["customer"] as? String ?: "Customer", fontWeight = FontWeight.Bold)
                            Text(m["phone"] as? String ?: "")
                            Text("Complaint/Bill: ${m["billNo"] ?: "Service"}")
                            Text("Outstanding: ₹${balance.toInt()}", color = Color(0xFFCE4949), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (khata.isEmpty()) item { Text("No outstanding customer balances.") }
            }
        }
    }

    if (addOpen) NewComplaintDialog(
        onDismiss = { addOpen = false },
        onSave = { customer, phone, issue, note ->
            val ref = root.child("complaints").push()
            val data = mapOf("customer" to customer, "phone" to phone, "issue" to issue,
                "note" to note, "bill" to 0, "paid" to 0, "status" to "Pending",
                "createdAt" to System.currentTimeMillis())
            ref.setValue(data); addOpen = false
        }
    )
    if (closeOpen && selected != null) {
        CloseComplaintDialog(selected!!, onDismiss = { closeOpen = false }) { bill, paid, note ->
            val c = selected!!
            val now = System.currentTimeMillis()
            val updates = mapOf<String, Any>(
                "bill" to bill, "paid" to paid, "note" to (if (note.isBlank()) c.note else note),
                "status" to "Closed", "closedAt" to now
            )
            root.child("complaints").child(c.id).updateChildren(updates)
            if (paid > 0) {
                val tx = root.child("txs").push()
                tx.setValue(mapOf("type" to "income", "amount" to paid,
                    "note" to "Complaint ${c.id} • ${c.customer}", "by" to "A", "date" to now))
            }
            val due = (bill - paid).coerceAtLeast(0.0)
            if (due > 0) {
                val khataRef = root.child("khata").push()
                khataRef.setValue(mapOf("customer" to c.customer, "phone" to c.phone,
                    "billNo" to c.id, "bill" to bill, "paid" to paid, "balance" to due,
                    "createdAt" to now, "status" to "Due"))
            }
            closeOpen = false
        }
    }
}

@Composable
private fun NewComplaintDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var customer by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var issue by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("New Complaint") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(customer, { customer = it }, label = { Text("Customer name") }, singleLine = true)
            OutlinedTextField(phone, { phone = it }, label = { Text("Mobile number") }, singleLine = true)
            OutlinedTextField(issue, { issue = it }, label = { Text("Complaint / Service") }, singleLine = true)
            OutlinedTextField(note, { note = it }, label = { Text("Initial note") })
        } },
        confirmButton = { TextButton(enabled = customer.isNotBlank() && issue.isNotBlank(),
            onClick = { onSave(customer.trim(), phone.trim(), issue.trim(), note.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun CloseComplaintDialog(
    complaint: ServiceComplaint,
    onDismiss: () -> Unit,
    onClose: (Double, Double, String) -> Unit
) {
    var bill by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(complaint.note) }
    val total = bill.toDoubleOrNull() ?: 0.0
    val received = paid.toDoubleOrNull() ?: 0.0
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Close Complaint & Generate Bill") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${complaint.customer} • ${complaint.issue}")
            OutlinedTextField(bill, { bill = it }, label = { Text("Final bill ₹") }, singleLine = true)
            OutlinedTextField(paid, { paid = it }, label = { Text("Payment received ₹") }, singleLine = true)
            val dueAmount = (total - received).coerceAtLeast(0.0)
            Text("Customer udhar: ₹${dueAmount.toInt()}")
            if (dueAmount > 0) {
                val upiUri = "upi://pay?pa=9803234408@ptyes&pn=AONE%20REFRIGERATION&am=${"%.2f".format(java.util.Locale.US, dueAmount)}&cu=INR&tn=Saada%20Hisab%20Bill"
                val qrBitmap = remember(upiUri) { createPaymentQr(upiUri) }
                qrBitmap?.let {
                    Image(bitmap = it.asImageBitmap(), contentDescription = "UPI payment QR",
                        modifier = Modifier.size(180.dp))
                    Text("Scan to pay ₹${dueAmount.toInt()} to 9803234408@ptyes",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            OutlinedTextField(note, { note = it }, label = { Text("Work completion note") })
        } },
        confirmButton = { TextButton(enabled = total > 0 && received >= 0 && received <= total,
            onClick = { onClose(total, received, note) }) { Text("Close & Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

private fun createPaymentQr(value: String): Bitmap? {
    return try {
        val hints = java.util.EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
        hints[EncodeHintType.MARGIN] = 1
        val matrix = MultiFormatWriter().encode(
            value,
            BarcodeFormat.QR_CODE,
            420,
            420,
            hints
        )
        Bitmap.createBitmap(420, 420, Bitmap.Config.RGB_565).also { bitmap ->
            for (x in 0 until 420) {
                for (y in 0 until 420) {
                    bitmap.setPixel(
                        x,
                        y,
                        if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
                    )
                }
            }
        }
    } catch (_: Exception) {
        null
    }
}
