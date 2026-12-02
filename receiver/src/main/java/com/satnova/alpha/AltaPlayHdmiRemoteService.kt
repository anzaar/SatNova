package com.satnova.alpha
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.os.Build
import com.altaplay.receiver.HdmiInputController

/** Persistent, user-enabled HDMI key bridge. System keys remain controlled by the TV. */
class AltaPlayHdmiRemoteService : AccessibilityService() {
 private val prefs by lazy { getSharedPreferences("zen4_hdmi_bridge", Context.MODE_PRIVATE) }
 private val setup by lazy { getSharedPreferences("altaplay_receiver_setup", Context.MODE_PRIVATE) }
 private var currentPackage = ""
 private val swallowed = mutableSetOf<Int>()
 private fun approved(pkg:String):Boolean {
  if(pkg.isBlank() || pkg==packageName) return false
  val known=listOf("com.android.tv","com.google.android.tv","com.droidlogic.tv","com.mediatek.wwtv.tvcenter","com.mediatek.tv","com.tcl.tv")
  return pkg in known || pkg==prefs.getString("confirmed_hdmi_package","")
 }
 private fun armed()=setup.getBoolean("setup_complete",false) && prefs.getBoolean("armed",false)
 override fun onServiceConnected() {
  super.onServiceConnected()
  serviceInfo=serviceInfo.apply { flags=flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS }
  prefs.edit().putBoolean("service_active",true).apply()
 }
 override fun onAccessibilityEvent(event:AccessibilityEvent?) {
  if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && event?.eventType!=AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
  currentPackage=event.packageName?.toString().orEmpty()
 }
 private fun startConnectionService() {
  val intent=Intent(this,AltaPlayConnectionService::class.java)
  try { if(Build.VERSION.SDK_INT>=26) startForegroundService(intent) else startService(intent) } catch (_:Exception) {}
 }
 private fun mapKey(code:Int):Int?=when(code) {
  KeyEvent.KEYCODE_DPAD_UP->1; KeyEvent.KEYCODE_DPAD_DOWN->2; KeyEvent.KEYCODE_DPAD_LEFT->3; KeyEvent.KEYCODE_DPAD_RIGHT->4
  KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_NUMPAD_ENTER->5
  KeyEvent.KEYCODE_MENU->6; KeyEvent.KEYCODE_BACK->7; KeyEvent.KEYCODE_CHANNEL_UP->69; KeyEvent.KEYCODE_CHANNEL_DOWN->70; KeyEvent.KEYCODE_GUIDE->32
  in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9->code-KeyEvent.KEYCODE_1+13; KeyEvent.KEYCODE_0->12
  in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9->code-KeyEvent.KEYCODE_NUMPAD_1+13; KeyEvent.KEYCODE_NUMPAD_0->12
  else->null
 }
 override fun onKeyEvent(event:KeyEvent?):Boolean {
  if(event==null || !armed()) return false
  if(event.keyCode in listOf(KeyEvent.KEYCODE_HOME,KeyEvent.KEYCODE_TV_INPUT,KeyEvent.KEYCODE_VOLUME_UP,KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.KEYCODE_VOLUME_MUTE,KeyEvent.KEYCODE_MUTE,KeyEvent.KEYCODE_POWER,KeyEvent.KEYCODE_SLEEP,KeyEvent.KEYCODE_SETTINGS,KeyEvent.KEYCODE_APP_SWITCH)) return false
  if(event.keyCode==KeyEvent.KEYCODE_TV_TELETEXT && approved(currentPackage)) {
   if(event.action==KeyEvent.ACTION_DOWN && event.repeatCount==0) {
    val opened=HdmiInputController.openSavedInput(this)
    if(opened) startConnectionService()
    return opened
   }
   return true
  }
  val mapped=mapKey(event.keyCode) ?: return false
  if(!approved(currentPackage)) return false
  if(event.action==KeyEvent.ACTION_UP) return swallowed.remove(event.keyCode)
  if(event.action!=KeyEvent.ACTION_DOWN) return false
  if(event.repeatCount>0 && event.repeatCount%3!=0) return swallowed.contains(event.keyCode)
  val sent=Zen4SessionHub.sendRemoteKey(mapped)
  if(sent) swallowed.add(event.keyCode)
  return sent
 }
 override fun onInterrupt() {}
 override fun onDestroy() { swallowed.clear(); prefs.edit().putBoolean("service_active",false).apply(); super.onDestroy() }
}