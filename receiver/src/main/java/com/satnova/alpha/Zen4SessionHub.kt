package com.satnova.alpha
import android.content.Context
import android.os.Handler
import android.os.Looper
/** Shares one authenticated Zen 4 socket between the screen and HDMI bridge. */
internal object Zen4SessionHub {
 private val guard=Any()
 private val main=Handler(Looper.getMainLooper())
 private fun onMain(action:()->Unit){if(Looper.myLooper()==Looper.getMainLooper())action() else main.post{action()}}
 private var client:Zen4Client?=null
 private val observers=linkedMapOf<Any,Zen4Client.Listener?>()
 private fun snapshot():List<Zen4Client.Listener> = synchronized(guard){observers.values.filterNotNull()}
 private val dispatcher=object:Zen4Client.Listener{
  override fun state(connected:Boolean,message:String){onMain{snapshot().forEach{it.state(connected,message)}}}
  override fun catalogue(channels:List<ZenChannel>){onMain{snapshot().forEach{it.catalogue(channels)}}}
  override fun playing(channelId:String){onMain{snapshot().forEach{it.playing(channelId)}}}
  override fun tuneConfirmed(channel:ZenChannel){onMain{snapshot().forEach{it.tuneConfirmed(channel)}}}
  override fun tuneFailed(channel:ZenChannel,reason:String){onMain{snapshot().forEach{it.tuneFailed(channel,reason)}}}
  // Stream callbacks were missing here: the receiver returned a 1009 URL,
  // but the screen never received it, so VLC was never started on the phone.
  override fun streamUrl(channel:ZenChannel,url:String){onMain{snapshot().forEach{it.streamUrl(channel,url)}}}
  override fun streamFailed(channel:ZenChannel,reason:String){onMain{snapshot().forEach{it.streamFailed(channel,reason)}}}
  override fun signalInfo(message:String){onMain{snapshot().forEach{it.signalInfo(message)}}}
 }
 fun attach(context:Context,owner:Any,listener:Zen4Client.Listener?=null):Zen4Client=synchronized(guard){
  val shared=client?:Zen4Client(context.applicationContext,dispatcher).also{client=it;it.start()}
  observers[owner]=listener
  if(listener!=null){listener.catalogue(shared.channels);listener.state(shared.connected,if(shared.connected)"Connecté · Zen 4" else "Recherche de Zen 4…")}
  shared
 }
 fun restart(context:Context):Zen4Client=synchronized(guard){
  client?.stop()
  Zen4Client(context.applicationContext,dispatcher).also{client=it;it.start()}
 }
 fun setHost(host:String):Boolean=synchronized(guard){client?.setHost(host)==true}
 fun sendRemoteKey(key:Int):Boolean=synchronized(guard){client?.sendRemoteKey(key)==true}
 fun detach(owner:Any){synchronized(guard){observers.remove(owner);if(observers.isEmpty()){client?.stop();client=null}}}
}
