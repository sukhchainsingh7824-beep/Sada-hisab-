package com.aone.saadahisabpro

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.database.FirebaseDatabase

class BikeTrackingService : Service(), LocationListener {
    companion object {
        const val ACTION_START = "START_RIDE"
        const val ACTION_STOP = "STOP_RIDE"
        private const val CHANNEL = "bike_tracking"
    }
    private lateinit var manager: LocationManager
    private var last: Location? = null
    private var distance = 0.0
    private var startAt = 0L
    private var rate = 0.0
    private var mileage = 0.0
    private val root by lazy { FirebaseDatabase.getInstance("https://khata-book-9f493-default-rtdb.firebaseio.com/").reference.child("saada_hisab_v6").child("9803234408_9877262675") }

    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val channel = NotificationChannel(CHANNEL, "Bike ride tracking", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                rate = intent.getDoubleExtra("rate", 0.0)
                mileage = intent.getDoubleExtra("mileage", 0.0)
                distance = 0.0
                last = null
                startAt = System.currentTimeMillis()
                startForeground(77, notification("Ride started • 0.00 KM"))
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    runCatching { manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, this) }
                    runCatching { manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 5f, this) }
                } else stopSelf()
                broadcast(true)
            }
            ACTION_STOP -> finishRide()
        }
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        val previous = last
        if (previous != null) {
            val delta = previous.distanceTo(location) / 1000.0
            if (delta in 0.002..2.0) distance += delta
        }
        last = location
        val litres = if (mileage > 0) distance / mileage else 0.0
        val cost = litres * rate
        root.child("trip_live").setValue(mapOf("running" to true, "km" to distance, "litres" to litres, "cost" to cost, "updatedAt" to System.currentTimeMillis()))
        broadcast(true)
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(77, notification("Ride in progress • %.2f KM".format(distance)))
    }

    private fun finishRide() {
        runCatching { manager.removeUpdates(this) }
        val litres = if (mileage > 0) distance / mileage else 0.0
        val cost = litres * rate
        val now = System.currentTimeMillis()
        val trip = mapOf<String, Any>("km" to distance, "litres" to litres, "cost" to cost, "petrolRate" to rate, "average" to mileage, "startAt" to startAt, "endAt" to now)
        val ref = root.child("trips").push()
        ref.setValue(trip)
        if (cost > 0) root.child("txs").push().setValue(mapOf("type" to "expense", "amount" to cost, "note" to "Bike petrol • %.2f KM".format(distance), "by" to "A", "date" to now))
        root.child("trip_live").setValue(mapOf("running" to false, "km" to distance, "updatedAt" to now))
        broadcast(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun broadcast(active: Boolean) {
        sendBroadcast(Intent("com.aone.saadahisabpro.TRIP_UPDATE").setPackage(packageName).putExtra("running", active).putExtra("km", distance))
    }
    private fun notification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("Saada Hisab Pro").setContentText(text).setOngoing(true).build()

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { runCatching { manager.removeUpdates(this) }; super.onDestroy() }
}
