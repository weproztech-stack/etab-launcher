package org.weproz.launcher

import android.app.AlertDialog
import android.app.DownloadManager
import android.app.admin.DevicePolicyManager
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File

data class AppConfig(val name: String, val packageName: String, val iconRes: Int)

class MainActivity : AppCompatActivity() {

    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private var clickCount = 0

    private val appList = listOf(
        AppConfig("Calculator", "com.miui.calculator", R.drawable.ic_calc),
        AppConfig("Clock", "com.android.deskclock", R.drawable.ic_clock),
        AppConfig("Camera", "com.android.camera", R.drawable.ic_camera),
        AppConfig("Gallery", "com.miui.gallery", R.drawable.ic_gallery),
        AppConfig("PDF Reader", "com.adobe.reader", R.drawable.ic_pdf),
        AppConfig("Compass", "com.ktwapps.digitalcompass", R.drawable.ic_compass),
        AppConfig("Weather", "com.miui.weather2", R.drawable.ic_weather),
        AppConfig("e-Tab", "org.weproz.etab", R.drawable.ic_etab),
        AppConfig("Teacher App", "com.eakpustak.teacher", R.drawable.ic_teacher),
        AppConfig("Student App", "com.siddharth.eakpustak_student", R.drawable.ic_student)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, MyDeviceAdminReceiver::class.java)

        // Device Owner check aur Safe Lock apply karna
        if (dpm.isDeviceOwnerApp(packageName)) {
            applySafeHomeLock(true)
        }

        setupUI()
        handleProvisioning()

        // Back button ko handle karna
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                Toast.makeText(this@MainActivity, "Home button locked for safety", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun applySafeHomeLock(active: Boolean) {
        try {
            if (active) {
                // Home App set karna (Persistent Preferred Activity)
                val filter = IntentFilter(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addCategory(Intent.CATEGORY_DEFAULT)
                }
                dpm.addPersistentPreferredActivity(adminComponent, filter,
                    ComponentName(this@MainActivity, MainActivity::class.java))

                // STATUS BAR OPEN RAKHNA HAI (Important to avoid crash)
                dpm.setStatusBarDisabled(adminComponent, false)
            } else {
                dpm.clearPackagePersistentPreferredActivities(adminComponent, packageName)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setupUI() {
        val tvTime = findViewById<TextView>(R.id.tvTime)
        val gridView = findViewById<GridView>(R.id.appsGrid)

        // 5 baar click karne par admin menu
        tvTime?.setOnClickListener {
            clickCount++
            if (clickCount >= 5) {
                showAdminPasswordDialog()
                clickCount = 0
            }
        }

        if (gridView != null) {
            gridView.adapter = AppAdapter(this, appList)
        }

        findViewById<Button>(R.id.btnWifi)?.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            } catch (e: Exception) {
                Toast.makeText(this, "Opening WiFi Settings...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleProvisioning() {
        val extras = intent.getBundleExtra("android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE")
        if (extras != null) {
            val studentUrl = extras.getString("student_url")
            val teacherUrl = extras.getString("teacher_url")
            val etabUrl = extras.getString("etab_url")

            checkAndDownload(studentUrl, "com.siddharth.eakpustak_student", "StudentApp.apk")
            checkAndDownload(teacherUrl, "com.eakpustak.teacher", "TeacherApp.apk")
            checkAndDownload(etabUrl, "org.weproz.etab", "EtabApp.apk")
        }
    }

    private fun showAdminPasswordDialog() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Enter PIN"
        }
        AlertDialog.Builder(this)
            .setTitle("Admin Unlock")
            .setView(input)
            .setPositiveButton("Unlock Home") { _, _ ->
                if (input.text.toString() == "1234") {
                    applySafeHomeLock(false)
                    Toast.makeText(this, "Home Unlocked. You can switch launchers.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun launchApp(pName: String) {
        try {
            val intent = packageManager.getLaunchIntentForPackage(pName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } else {
                Toast.makeText(this, "App not installed", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Launch error", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkAndDownload(url: String?, pName: String, fileName: String) {
        if (!url.isNullOrEmpty() && !isAppInstalled(pName)) {
            startDownload(url, fileName)
        }
    }

    private fun isAppInstalled(pName: String): Boolean = try {
        packageManager.getPackageInfo(pName, 0)
        true
    } catch (e: Exception) {
        false
    }

    private fun startDownload(url: String, fileName: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = dm.enqueue(request)

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                    if (id == downloadId) {
                        installApp(fileName)
                        // Receiver ko unregister karna mat bhulna memory ke liye
                        try { context?.unregisterReceiver(this) } catch (e: Exception) {}
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun installApp(fileName: String) {
        try {
            val file = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fileName)
            if (!file.exists()) return
            val contentUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                data = contentUri
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private inner class AppAdapter(context: Context, private val apps: List<AppConfig>) : BaseAdapter() {
        override fun getCount(): Int = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: LayoutInflater.from(parent?.context).inflate(R.layout.item_app_icon, parent, false)
            val icon = view.findViewById<ImageView>(R.id.imgIcon)
            val title = view.findViewById<TextView>(R.id.txtTitle)

            icon?.setImageResource(apps[position].iconRes)
            title?.text = apps[position].name

            view.setOnClickListener { launchApp(apps[position].packageName) }
            return view
        }
    }
}