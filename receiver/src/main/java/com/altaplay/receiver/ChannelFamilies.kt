package com.altaplay.receiver

import android.content.SharedPreferences
import com.satnova.alpha.ZenChannel
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** Presentation-only groups. They never alter the receiver's service order or names. */
internal class ChannelFamilies(private val prefs: SharedPreferences) {
 data class Tile(val key:String?,val label:String,val members:List<ZenChannel>){
  val first:ZenChannel get()=members.first()
 }
 private val defaults=linkedMapOf(
  "auto:alaoula" to "Al Aoula","auto:2m" to "2M","auto:arryadia" to "Arryadia",
  "auto:beinsports" to "beIN SPORTS","auto:mbc" to "MBC","auto:medi1" to "Medi1","auto:natgeo" to "National Geographic",
  "auto:aljazeera" to "Al Jazeera","auto:alkass" to "Alkass")
 private val assignmentsKey="receiver_group_assignments_v1"
 private val labelsKey="receiver_group_labels_v1"
 private val solo="solo"
 private fun assignments()=try{JSONObject(prefs.getString(assignmentsKey,"{}")?:"{}")}catch(_:Exception){JSONObject()}
 private fun labels()=try{JSONObject(prefs.getString(labelsKey,"{}")?:"{}")}catch(_:Exception){JSONObject()}
 fun nameOf(key:String)=labels().optString(key,if(key.startsWith("duplicate:"))key.removePrefix("duplicate:").replaceFirstChar{it.titlecase(Locale.ROOT)}
  else defaults[key]?:key.removePrefix("custom:"))
 private fun norm(raw:String)=Normalizer.normalize(raw,Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"")
  .lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+")," ").trim().replace(Regex("\\s+")," ")
 private fun family(c:ZenChannel):String?=when{
  Regex("^(?:al aoula|alaoula|aloula|al oula|الاولى)(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:alaoula"
  Regex("^2m(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:2m"
  Regex("^(?:arryadia|arriadia|aryadia|الرياضية)(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:arryadia"
  Regex("^bein\\s*sports?(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:beinsports"
  Regex("^mbc\\s*\\d|^mbc\\s*(?:action|drama|max|bollywood|plus)\\b").containsMatchIn(norm(c.name))->"auto:mbc"
  Regex("^medi\\s*1(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:medi1"
  Regex("^(?:nat\\s*geo|national\\s*geographic)(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:natgeo"
  Regex("^(?:al\\s*jazeera|aljazeera|الجزيرة)(?:\\b|$)").containsMatchIn(norm(c.name))->"auto:aljazeera"
  Regex("^al\\s*kass\\b|^alkass\\b").containsMatchIn(norm(c.name))->"auto:alkass"
  else->null
 }
 private fun base(raw:String)=norm(raw).replace(Regex("\\b(?:hd|sd|uhd|4k|fhd|fullhd|h265|hevc|mpeg4|tnt)\\b")," ")
  .replace(Regex("\\s+")," ").trim().takeIf{it.length>=3&&it !in setOf("tv","test","radio","channel")}.orEmpty()
 fun tiles(input:List<ZenChannel>):List<Tile>{
  val sorted=input.filter{!it.radio}.sortedBy{it.position}
  val manual=assignments()
  val counts=sorted.groupingBy{base(it.name)}.eachCount()
  fun key(c:ZenChannel):String?{
   val override=manual.optString(c.id,"")
   if(override==solo)return null
   if(override.isNotBlank())return override
   return family(c)?:base(c.name).takeIf{it.isNotBlank()&&(counts[it]?:0)>=2}?.let{"duplicate:$it"}
  }
  val grouped=sorted.groupBy(::key);val seen=mutableSetOf<String>();val result=mutableListOf<Tile>()
  sorted.forEach{c->val k=key(c)
   if(k==null)result.add(Tile(null,c.name,listOf(c)))
   else if(seen.add(k)){val members=grouped[k].orEmpty()
    result.add(if(members.size==1&&!k.startsWith("custom:"))Tile(null,c.name,members) else Tile(k,nameOf(k),members))}
  }
  return result
 }
 fun create(label:String):String?{
  val v=label.trim().take(40);if(v.isBlank()||v.contains('\n'))return null
  val key="custom:"+UUID.randomUUID();val data=labels().put(key,v)
  prefs.edit().putString(labelsKey,data.toString()).apply();return key
 }
 fun rename(key:String,label:String):Boolean{
  val v=label.trim().take(40);if(v.isBlank()||v.contains('\n'))return false
  val data=labels();data.put(key,v);prefs.edit().putString(labelsKey,data.toString()).apply();return true
 }
 fun assign(id:String,key:String?){val data=assignments();if(key==null)data.remove(id)else data.put(id,key);prefs.edit().putString(assignmentsKey,data.toString()).apply()}
 fun remove(id:String)=assign(id,solo)
 fun ungroup(tile:Tile){tile.members.forEach{remove(it.id)};tile.key?.takeIf{it.startsWith("custom:")}?.let{key->
  val l=labels();l.remove(key);prefs.edit().putString(labelsKey,l.toString()).apply()
 }}
 fun delete(key:String){val data=assignments();val keys=data.keys().asSequence().toList();keys.filter{data.optString(it)==key}.forEach(data::remove)
  val l=labels();l.remove(key);prefs.edit().putString(assignmentsKey,data.toString()).putString(labelsKey,l.toString()).apply()}
 fun customKeys()=labels().keys().asSequence().toList().map{it to nameOf(it)}
 fun keysFor(channels:List<ZenChannel>)=tiles(channels).mapNotNull{tile->tile.key?.let{it to tile.label}}.distinct()
}

internal object ChannelDescription {
 private fun norm(s:String)=Normalizer.normalize(s,Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"")
  .lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+")," ").trim()
 fun tnt(c:ZenChannel):Boolean{
  if(c.radio||c.frequencyMhz!=11180)return false
  val n=norm(c.name)
  return listOf("al aoula","alaoula","aloula","al oula","2m","arryadia","arriadia","aryadia",
   "athaqafia","atthaqafia","assadissa","aflam","tamazight","al maghribia","medi1","medi 1","laayoune",
   "الاولى","الرياضية","الثقافية").any{n==it||n.startsWith("$it ")}
 }
}
