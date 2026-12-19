package link.zv

import android.Manifest.permission.*
import android.app.AlertDialog
import android.bluetooth.*
import android.bluetooth.le.*
import android.net.*
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

class Nearby(val a:MainActivity){
    var request:ConnectivityManager.NetworkCallback?=null
    private var scanning:Job?=null
    private var ble=false
    private val permissions=a.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        if(it.values.all{v->v}){if(ble)scan() else join()}
        else a.toast("权限未授予，仍可手动连接相机 Wi-Fi")
    }
    fun start(bluetooth:Boolean){
        ble=bluetooth
        val sdk=Build.VERSION.SDK_INT
        val need=when{
            ble && sdk>=31->arrayOf(BLUETOOTH_SCAN,BLUETOOTH_CONNECT)
            !ble && sdk>=33->arrayOf(NEARBY_WIFI_DEVICES)
            else->arrayOf(ACCESS_COARSE_LOCATION,ACCESS_FINE_LOCATION)
        }
        if(ACCESS_FINE_LOCATION in need)AlertDialog.Builder(a).setMessage("此系统版本要求定位权限才能发现附近设备。应用不记录位置。")
            .setPositiveButton("继续"){_,_->permissions.launch(need)}.setNegativeButton("取消",null).show()
        else permissions.launch(need)
    }
    @android.annotation.SuppressLint("MissingPermission")
    private fun scan(){
        scanning?.cancel()
        val adapter=a.getSystemService(BluetoothManager::class.java).adapter
        val scanner=adapter?.bluetoothLeScanner?:return a.toast("蓝牙未开启，可直接使用 Wi-Fi")
        val names=linkedSetOf<String>()
        val message=a.label("正在寻找 ZV-E10M2…")
        val dialog=AlertDialog.Builder(a).setTitle("蓝牙发现 · 仅扫描").setView(message).setPositiveButton("关闭",null).show()
        fun add(d:BluetoothDevice,name:String?){
            val n=name?:return
            if(!n.contains("ZV-E10",true))return
            names.add(if(d.bondState==BluetoothDevice.BOND_BONDED)"已配对 · $n" else "附近 · $n")
            message.text=names.sortedByDescending{it.startsWith("已配对")}.joinToString("\n")
        }
        adapter.bondedDevices.forEach{add(it,it.name)}
        val cb=object:ScanCallback(){
            override fun onScanResult(callbackType:Int,result:ScanResult){add(result.device,result.scanRecord?.deviceName)}
            override fun onScanFailed(errorCode:Int){message.text="扫描失败 · $errorCode"}
        }
        scanning=a.lifecycleScope.launch{
            try{
                scanner.startScan(cb);delay(9000)
                if(names.isEmpty())message.text="未发现匹配设备，请直接使用 Wi-Fi"
                a.vm.log("BLE 匹配名称数 ${names.size}")
            }finally{runCatching{scanner.stopScan(cb)}}
        }
        dialog.setOnDismissListener{scanning?.cancel()}
    }
    fun release(){
        request?.let{runCatching{a.vm.cm.unregisterNetworkCallback(it)}}
        request=null
    }
    private fun join()=with(a){
        val box=column()
        val ssid=EditText(a).apply{hint="相机显示的 SSID";isSingleLine=true}
        val pass=EditText(a).apply{hint="Wi-Fi 密码";isSaveEnabled=false;inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD}
        box.item(ssid);box.item(pass)
        val dialog=AlertDialog.Builder(a).setTitle("加入相机 Wi-Fi · WPA2").setView(box).setNegativeButton("取消",null)
            .setPositiveButton("请求连接"){_,_->
                runCatching{
                    val spec=WifiNetworkSpecifier.Builder().setSsid(ssid.text.toString()).setWpa2Passphrase(pass.text.toString()).build()
                    val req=NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                        .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
                    release()
                    request=object:ConnectivityManager.NetworkCallback(){
                        override fun onAvailable(network:Network){vm.preferred=network;runOnUiThread{toast("已加入 Wi-Fi，请连接相机")}}
                        override fun onLost(network:Network){if(vm.preferred==network)vm.preferred=null}
                        override fun onUnavailable(){runOnUiThread{toast("请求未完成，请改用系统 Wi-Fi")}}
                    }.also{vm.cm.requestNetwork(req,it,30000)}
                }.onFailure{toast("连接请求失败，请使用系统 Wi-Fi")}
            }.create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
    }
}
