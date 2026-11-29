package com.satnova.alpha
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
/** Optional explicitly armed HDMI key bridge. TV system keys are never forwarded. */
class AltaPlayHdmiRemoteService:AccessibilityService(){
 private val prefs by lazy{getSharedPreferences("zen4_hdmi_bridge",Context.MODE_PRIVATE)}
 private var currentPackage=""
 private val swallowed=mutableSetOf<Int>()
 private fun approved(pkg:String):Boolean{
  if(pkg.isBlank()||pkg==packageName)return false
  val known=listOf("com.android.tv","com.google.android.tv","com.droidlogic.tv","com.mediatek.wwtv.tvcenter","com.mediatek.tv","com.tcl.tv")
  return pkg in known||pkg==prefs.getString("confirmed_hdmi_package","")
 }
 private fun armed():Boolean{
  if(!prefs.getBoolean("armed",false))return false
  val since=prefs.getLong("armed_since",0L)
  if(since<=0L||System.currentTimeMillis()-since !in 0..7200000L){prefs.edit().putBoolean("armed",false).apply();return false}
  return true
 }
 override fun onServiceConnected(){super.onServiceConnected();serviceInfo=serviceInfo.apply{flags=flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS};Zen4SessionHub.attach(this,this);prefs.edit().putBoolean("service_active",true).apply()}
 override fun onAccessibilityEvent(event:AccessibilityEvent?){
  if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED&&event?.eventType!=AccessibilityEvent.TYPE_WINDOWS_CHANGED)return
  val pkg=event.packageName?.toString().orEmpty();if(pkg.isBlank()||!armed())return
  currentPackage=pkg
  if(pkg==packageName){if(prefs.getBoolean("hdmi_seen",false)){prefs.edit().putBoolean("armed",false).putBoolean("hdmi_seen",false).apply();swallowed.clear()}}
  else if(pkg !in listOf("com.android.systemui","com.android.settings","com.google.android.tvlauncher","com.google.android.apps.tv.launcherx")){
   if(approved(pkg))prefs.edit().putBoolean("hdmi_seen",true).apply()
   else if(prefs.getBoolean("hdmi_seen",false)){prefs.edit().putBoolean("armed",false).putBoolean("hdmi_seen",false).apply();swallowed.clear()}
  }
 }
 private fun mapKey(code:Int):Int?=when(code){
  KeyEvent.KEYCODE_DPAD_UP->1;KeyEvent.KEYCODE_DPAD_DOWN->2;KeyEvent.KEYCODE_DPAD_LEFT->3;KeyEvent.KEYCODE_DPAD_RIGHT->4
  KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_NUMPAD_ENTER->5
  KeyEvent.KEYCODE_MENU->6;KeyEvent.KEYCODE_BACK->7;KeyEvent.KEYCODE_CHANNEL_UP->69;KeyEvent.KEYCODE_CHANNEL_DOWN->70;KeyEvent.KEYCODE_GUIDE->32
  in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9->code-KeyEvent.KEYCODE_1+13;KeyEvent.KEYCODE_0->12
  in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9->code-KeyEvent.KEYCODE_NUMPAD_1+13;KeyEvent.KEYCODE_NUMPAD_0->12
  else->null
 }
 override fun onKeyEvent(event:KeyEvent?):Boolean{
  if(event==null||!armed())return false
  if(event.keyCode in listOf(KeyEvent.KEYCODE_HOME,KeyEvent.KEYCODE_TV_INPUT,KeyEvent.KEYCODE_VOLUME_UP,KeyEvent.KEYCODE_VOLUME_DOWN,KeyEvent.KEYCODE_VOLUME_MUTE,KeyEvent.KEYCODE_MUTE,KeyEvent.KEYCODE_POWER,KeyEvent.KEYCODE_SLEEP,KeyEvent.KEYCODE_SETTINGS,KeyEvent.KEYCODE_APP_SWITCH))return false
  val mapped=mapKey(event.keyCode)?:return false
  if(!approved(currentPackage))return false
  if(event.action==KeyEvent.ACTION_UP)return swallowed.remove(event.keyCode)
  if(event.action!=KeyEvent.ACTION_DOWN)return false
  if(event.repeatCount>0&&event.repeatCount%3!=0)return swallowed.contains(event.keyCode)
  val sent=Zen4SessionHub.sendRemoteKey(mapped);if(sent)swallowed.add(event.keyCode);return sent
 }
 override fun onInterrupt(){}
 override fun onDestroy(){Zen4SessionHub.detach(this);swallowed.clear();prefs.edit().putBoolean("service_active",false).putBoolean("armed",false).apply();super.onDestroy()}
}