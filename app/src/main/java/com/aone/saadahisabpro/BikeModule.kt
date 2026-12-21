package com.aone.saadahisabpro

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.firebase.database.*

private const val TRIP_ACTION = "com.aone.saadahisabpro.TRIP_UPDATE"

@Composable
fun BikePetrolScreen() {
    val context = LocalContext.current
    val root = remember { FirebaseDatabase.getInstance("https://khata-book-9f493-default-rtdb.firebaseio.com/").reference.child("saada_hisab_v6").child("9803234408_9877262675") }
    var petrolRate by remember { mutableStateOf("100") }
    var mileage by remember { mutableStateOf("40") }
    var running by remember { mutableStateOf(false) }
    var km by remember { mutableStateOf(0.0) }
    var trips by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var permissionGranted by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (permissionGranted) startRide(context, petrolRate.toDoubleOrNull() ?: 0.0, mileage.toDoubleOrNull() ?: 0.0)
    }
    DisposableEffect(root) {
        val tripRef = root.child("trips")
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                trips = s.children.mapNotNull { it.value as? Map<String, Any> }.sortedByDescending { (it["startAt"] as? Number)?.toLong() ?: 0L }
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        tripRef.addValueEventListener(listener)
        onDispose { tripRef.removeEventListener(listener) }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                running = i?.getBooleanExtra("running", false) ?: false
                km = i?.getDoubleExtra("km", 0.0) ?: km
            }
        }
        val filter = IntentFilter(TRIP_ACTION)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED) else context.registerReceiver(receiver, filter)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Bike Petrol & GPS Tracker", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(petrolRate, { petrolRate = it }, label = { Text("Petrol rate ₹ / litre") }, singleLine = true)
        OutlinedTextField(mileage, { mileage = it }, label = { Text("Bike average KM / litre") }, singleLine = true)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (running) "Ride in progress" else "Ready to start")
                Text("Distance: %.2f KM".format(km), style = MaterialTheme.typography.headlineMedium)
                val litres = km / (mileage.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0)
                Text("Estimated petrol: %.2f L".format(litres))
                Text("Estimated cost: ₹%.2f".format(litres * (petrolRate.toDoubleOrNull() ?: 0.0)))
                if (!running) Button(onClick = {
                    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (fine || coarse) startRide(context, petrolRate.toDoubleOrNull() ?: 0.0, mileage.toDoubleOrNull() ?: 0.0)
                    else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, modifier = Modifier.fillMaxWidth()) { Text("START RIDE") }
                else Button(onClick = { context.startService(Intent(context, BikeTrackingService::class.java).setAction(BikeTrackingService.ACTION_STOP)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("STOP RIDE & SAVE") }
            }
        }
        Text("Trip History", style = MaterialTheme.typography.titleLarge)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(trips) { t ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("%.2f KM".format((t["km"] as? Number)?.toDouble() ?: 0.0))
                        Text("Petrol: %.2f L • Cost: ₹%.2f".format((t["litres"] as? Number)?.toDouble() ?: 0.0, (t["cost"] as? Number)?.toDouble() ?: 0.0))
                        Text("Saved trip", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private fun startRide(context: Context, rate: Double, mileage: Double) {
    val i = Intent(context, BikeTrackingService::class.java).apply {
        action = BikeTrackingService.ACTION_START
        putExtra("rate", rate)
        putExtra("mileage", mileage)
    }
    ContextCompat.startForegroundService(context, i)
}
