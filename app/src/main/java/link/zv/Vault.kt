package link.zv

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import java.security.KeyStore
import java.util.Base64
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray

private fun key():SecretKey {
    val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    return store.getKey("camera",null) as? SecretKey ?: KeyGenerator.getInstance(KEY_ALGORITHM_AES,"AndroidKeyStore").run{
        init(KeyGenParameterSpec.Builder("camera",PURPOSE_ENCRYPT or PURPOSE_DECRYPT).setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
        generateKey()
    }
}
fun Camera.save(login:Login,host:String){
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.ENCRYPT_MODE,key())
    val data=JSONArray(listOf(login.user,login.pass,login.pin,host)).toString().toByteArray()
    prefs.edit().putString("auth",Base64.getEncoder().encodeToString(c.iv+c.doFinal(data))).apply()
}
fun Camera.restore():Pair<Login,String>?=runCatching{
    val data=Base64.getDecoder().decode(prefs.getString("auth",null)?:return null)
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data,0,12))
    val a=JSONArray(String(c.doFinal(data,12,data.size-12)))
    Login(a.getString(0),a.getString(1),a.getString(2)) to a.getString(3)
}.getOrNull()
