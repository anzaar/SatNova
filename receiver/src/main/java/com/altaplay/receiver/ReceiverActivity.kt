package com.altaplay.receiver

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.satnova.alpha.ChannelLogoStore
import com.satnova.alpha.Zen4Client
import com.satnova.alpha.Zen4SessionHub
import com.satnova.alpha.ZenChannel
import org.json.JSONArray
import java.util.Locale

/** Independent channel UI. All names, logos, categories and ordering are local to this app. */
class ReceiverActivity : Activity(), Zen4Client.Listener {
 private lateinit var client:Zen4Client
 private lateinit var logos:ChannelLogoStore
 private lateinit var status:TextView
 private lateinit var channelList:LinearLayout
 private lateinit var countLabel:TextView
 private lateinit var search:EditText
 private val channels=mutableListOf<ZenChannel>()
 private val expanded=mutableSetOf<String>()
 private var filter="ALL"
 private var pendingLogo:ZenChannel?=null
 private val prefs by lazy{getSharedPreferences("altaplay_receiver_ui",MODE_PRIVATE)}
 private val bridge by lazy{getSharedPreferences("zen4_hdmi_bridge",MODE_PRIVATE)}
 private val ink=0xFF18242D.toInt()
 private val muted=0xFF687680.toInt()
 private val green=0xFF438B73.toInt()
 private val bg=0xEEF0F4F6.toInt()

 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  window.statusBarColor=0xFFE9EEF1.toInt();window.navigationBarColor=0xFFE9EEF1.toInt()
  window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
  window.decorView.setBackgroundColor(bg)
  logos=ChannelLogoStore(applicationContext){render()}
  buildUi()
  client=Zen4SessionHub.attach(this,this,this)
 }
 private fun dp(n:Int)= (n*resources.displayMetrics.density).toInt()
 private fun shape(color:Int,stroke:Int=0,radius:Int=14)=GradientDrawable().apply{
  setColor(color);cornerRadius=dp(radius).toFloat();if(stroke!=0)setStroke(dp(1),stroke)
 }
 private fun label(s:String,size:Float=14f,color:Int=ink,bold:Boolean=false)=TextView(this).apply{
  text=s;textSize=size;setTextColor(color);if(bold)setTypeface(typeface,Typeface.BOLD)
 }
 private fun button(s:String,primary:Boolean=false,click:()->Unit)=label(s,14f,if(primary)Color.WHITE else ink,true).apply{
  gravity=Gravity.CENTER;setPadding(dp(13),dp(10),dp(13),dp(10))
  background=shape(if(primary)green else Color.WHITE,if(primary)0 else 0xFFD9E1E6.toInt())
  isFocusable=true;setOnClickListener{click()}
 }
 private fun buildUi(){
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(17),dp(13),dp(17),dp(10));background=shape(bg,0,0)}
  val head=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
  head.addView(ImageView(this).apply{setImageResource(R.drawable.altaplay_receiver_mark);scaleType=ImageView.ScaleType.FIT_CENTER},
   LinearLayout.LayoutParams(dp(54),dp(54)))
  val titles=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  titles.addView(label("AltaPlay Receiver",24f,ink,true))
  status=label("Recherche du Zen 4…",13f,muted);titles.addView(status)
  head.addView(titles,LinearLayout.LayoutParams(0,-2,1f))
  head.addView(button("⚙ Réglages"){settings()})
  root.addView(head)
  val searchBox=LinearLayout(this).apply{setPadding(dp(10),0,dp(10),0);background=shape(Color.WHITE,0xFFDDE4E8.toInt())}
  search=EditText(this).apply{
   hint="Rechercher une chaîne…";textSize=15f;setTextColor(ink);setHintTextColor(muted)
   setSingleLine(true);imeOptions=EditorInfo.IME_ACTION_SEARCH;background=null
   addTextChangedListener(object:android.text.TextWatcher{
    override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
    override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){render()}
    override fun afterTextChanged(s:android.text.Editable?){}
   })
  }
  searchBox.addView(search,LinearLayout.LayoutParams(-1,-2))
  root.addView(searchBox,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(11)})
  val horizontal=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
  val controls=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
  controls.addView(button("إعادة البحث",true){client=Zen4SessionHub.restart(this@ReceiverActivity)},LinearLayout.LayoutParams(-2,-2).apply{rightMargin=dp(7)})
  listOf("الكل" to "ALL","★ المفضلة" to "FAV","TNT" to "TNT","Radio" to "RADIO").forEach{(title,key)->
   controls.addView(button(title){filter=key;render()},LinearLayout.LayoutParams(-2,-2).apply{rightMargin=dp(6)})
  }
  horizontal.addView(controls)
  root.addView(horizontal,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(9)})
  countLabel=label("القنوات المستلمة فعلياً",15f,ink,true)
  countLabel.setPadding(dp(2),dp(12),0,dp(8));root.addView(countLabel)
  channelList=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  val scroll=ScrollView(this).apply{isFillViewport=true;addView(channelList)}
  root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
  setContentView(root)
 }
 override fun state(connected:Boolean,message:String){status.text=message;status.setTextColor(if(connected)green else 0xFFB17A42.toInt())}
 override fun catalogue(channels:List<ZenChannel>){this.channels.clear();this.channels.addAll(channels);render()}
 override fun playing(channelId:String){channels.firstOrNull{it.id==channelId}?.let{status.text="القناة الحالية: ${name(it)}"}}
 override fun tuneConfirmed(channel:ZenChannel){status.text="تم تأكيد القناة · ${name(channel)}";status.setTextColor(green)}
 override fun tuneFailed(channel:ZenChannel,reason:String){status.text="تعذر تشغيل ${name(channel)} · $reason";status.setTextColor(0xFFB45D55.toInt())}
 private fun name(c:ZenChannel)=prefs.getString("name_${c.id}",null)?.takeIf{it.isNotBlank()}?:c.name
 private fun setOfIds(key:String)=prefs.getStringSet(key,emptySet())?.toMutableSet()?:mutableSetOf()
 private fun ordered(list:List<ZenChannel>):List<ZenChannel>{
  val ids=try{val a=JSONArray(prefs.getString("order","[]"));(0 until a.length()).map{a.optString(it)}}catch(_:Exception){emptyList()}
  val rank=ids.withIndex().associate{it.value to it.index}
  return list.sortedWith(compareBy<ZenChannel>{rank[it.id]?:Int.MAX_VALUE}.thenBy{it.position})
 }
 private fun firstLetter(c:ZenChannel):String{
  val s=name(c).trimStart();if(s.isBlank())return "#"
  return String(Character.toChars(s.codePointAt(0))).uppercase(Locale.ROOT)
 }
 private fun render(){
  if(!::channelList.isInitialized)return
  channelList.removeAllViews()
  val fav=setOfIds("favs");val tnt=setOfIds("tnt")
  val q=if(::search.isInitialized)search.text.toString().trim().lowercase(Locale.ROOT) else ""
  val visible=ordered(channels).filter{c->
   when(filter){"FAV"->c.id in fav;"TNT"->c.tnt||c.id in tnt;"RADIO"->c.radio;else->true} &&
    (q.isBlank()||name(c).lowercase(Locale.ROOT).contains(q))
  }
  countLabel.text=when(filter){"FAV"->"المفضلة · ${visible.size}";"TNT"->"مجموعة TNT · ${visible.size}";"RADIO"->"الإذاعات · ${visible.size}";else->"القنوات المستلمة فعلياً · ${visible.size}"}
  if(visible.isEmpty()){channelList.addView(label(if(channels.isEmpty())"في انتظار قائمة القنوات من Zen 4…" else "لا توجد قنوات في هذا القسم.",15f,muted).apply{setPadding(dp(10),dp(22),dp(10),dp(22))});return}
  visible.groupBy(::firstLetter).toSortedMap().forEach{(letter,family)->
   val fold=family.size>4&&q.isBlank();val open=!fold||letter in expanded
   if(fold)channelList.addView(label("$letter     ${family.size} chaînes     ${if(open)"−" else "+"}",15f,ink,true).apply{
    setPadding(dp(14),dp(12),dp(14),dp(12));background=shape(0xFFE3E9ED.toInt(),0xFFD5DEE4.toInt())
    isClickable=true;setOnClickListener{if(!expanded.add(letter))expanded.remove(letter);render()}
   },LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(7);bottomMargin=dp(5)})
   if(open)family.forEach{channelList.addView(row(it))}
  }
 }
 private fun row(c:ZenChannel):View{
  val row=LinearLayout(this).apply{
   orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
   setPadding(dp(9),dp(7),dp(10),dp(7));background=shape(0xDFFFFFFF.toInt(),0xFFDCE4E8.toInt())
   isClickable=true;isFocusable=true;setOnClickListener{details(c)};setOnLongClickListener{details(c);true}
  }
  val logo=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER;setPadding(dp(3),dp(3),dp(3),dp(3));background=shape(0xFFF4F6F7.toInt(),0xFFE0E6EA.toInt());contentDescription="Logo ${name(c)}"}
  row.addView(logo,LinearLayout.LayoutParams(dp(52),dp(52)));logos.bind(logo,c)
  val col=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(11),0,dp(4),0)}
  col.addView(label(name(c),15f,ink,true))
  val tags=mutableListOf<String>();if(c.radio)tags.add("RADIO");c.definition?.let(tags::add)
  if(c.encrypted==true)tags.add("CRYPTÉ");if(c.tnt||c.id in tntIds())tags.add("TNT");if(c.id in favIds())tags.add("★")
  col.addView(label(tags.joinToString(" · ").ifBlank{"Chaîne TV"},11f,muted))
  row.addView(col,LinearLayout.LayoutParams(0,-2,1f));row.addView(label("›",24f,muted))
  return row.apply{layoutParams=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(6)}}
 }
 private fun favIds()=setOfIds("favs")
 private fun tntIds()=setOfIds("tnt")
 private fun details(c:ZenChannel){
  val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(18),dp(16),dp(18),dp(8))}
  val logo=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER;setPadding(dp(8),dp(8),dp(8),dp(8));background=shape(0xFFF1F4F6.toInt(),0xFFDCE4E8.toInt(),18)}
  body.addView(logo,LinearLayout.LayoutParams(dp(142),dp(112)));logos.bind(logo,c)
  body.addView(label(name(c),19f,ink,true).apply{gravity=Gravity.CENTER;setPadding(0,dp(10),0,dp(5))})
  val info=listOfNotNull(if(c.radio)"Radio" else "Télévision",c.definition,c.frequencyMhz?.let{"$it MHz"},if(c.encrypted==true)"Cryptée" else null,if(c.tnt||c.id in tntIds())"TNT" else null).joinToString(" · ")
  body.addView(label(info,12f,muted).apply{gravity=Gravity.CENTER})
  val dialog=AlertDialog.Builder(this).setView(body).create()
  val actions=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),0,dp(16),dp(14))}
  fun addAction(s:String,fn:()->Unit){actions.addView(button(s){fn()},LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(6)})}
  addAction("اختيار القناة على Zen 4"){val result=client.tuneDetailed(c);status.text=when(result){
   Zen4Client.TuneResult.SENT->"أُرسل الأمر · في انتظار تأكيد Zen 4";Zen4Client.TuneResult.DISCONNECTED->"Zen 4 غير متصل"
   Zen4Client.TuneResult.CHANNEL_NOT_FOUND->"القناة غير موجودة في الكتالوج";Zen4Client.TuneResult.SEND_FAILED->"فشل إرسال الأمر"};dialog.dismiss()}
  addAction("تغيير الاسم"){dialog.dismiss();rename(c)}
  addAction("إضافة / تغيير الشعار"){pendingLogo=c;dialog.dismiss();pickLogo()}
  addAction(if(c.id in favIds())"إزالة من المفضلة" else "إضافة للمفضلة ★"){toggle("favs",c.id);dialog.dismiss();render()}
  addAction(if(c.id in tntIds())"إزالة من TNT" else "إضافة إلى مجموعة TNT"){toggle("tnt",c.id);dialog.dismiss();render()}
  val moves=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  moves.addView(button("↑ تقديم"){move(c,-1);dialog.dismiss()},LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(4)})
  moves.addView(button("↓ تأخير"){move(c,1);dialog.dismiss()},LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(4)})
  actions.addView(moves);body.addView(actions);dialog.show()
 }
 private fun rename(c:ZenChannel){val edit=EditText(this).apply{setText(name(c));setSingleLine(true)}
  AlertDialog.Builder(this).setTitle("تعديل اسم القناة").setView(edit).setNegativeButton("إلغاء",null)
   .setPositiveButton("حفظ"){_,_->prefs.edit().putString("name_${c.id}",edit.text.toString().trim()).apply();render()}.show()}
 private fun toggle(key:String,id:String){val set=setOfIds(key);if(!set.add(id))set.remove(id);prefs.edit().putStringSet(key,set).apply()}
 private fun move(c:ZenChannel,direction:Int){val list=ordered(channels).toMutableList();val from=list.indexOfFirst{it.id==c.id};if(from<0)return
  val to=(from+direction).coerceIn(0,list.lastIndex);if(from==to)return
  val item=list.removeAt(from);list.add(to,item);prefs.edit().putString("order",JSONArray().apply{list.forEach{put(it.id)}}.toString()).apply();render()}
 private fun pickLogo(){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="image/*"},701)}
 @Deprecated("Compatibility callback")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data)
  if(requestCode!=701||resultCode!=RESULT_OK)return
  val c=pendingLogo?:return;val uri:Uri=data?.data?:return
  val ok=try{contentResolver.openInputStream(uri)?.use{logos.importCustomLogo(c,it)}==true}catch(_:Exception){false}
  status.text=if(ok)"تم حفظ الشعار محلياً" else "تعذر حفظ الصورة؛ جرّب PNG أو JPG أو SVG"
  pendingLogo=null;render()
 }
 private fun settings(){
  val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(16),dp(18),dp(10))}
  body.addView(label("التحكم عن بُعد أثناء HDMI",19f,ink,true))
  body.addView(label("فعّل خدمة إمكانية الوصول لتلقي أزرار الاتجاهات والأرقام والقنوات أثناء مشاهدة HDMI. الخدمة اختيارية وتعمل فقط بعد تسليح جلسة مؤقتة لمدة ساعتين. زر HOME وHDMI والصوت والطاقة يبقون للتلفاز.",13f,muted).apply{setPadding(0,dp(8),0,dp(12))})
  body.addView(label(if(bridge.getBoolean("service_active",false))"خدمة إمكانية الوصول: مفعّلة" else "خدمة إمكانية الوصول: غير مفعّلة",13f,green,true).apply{setPadding(0,0,0,dp(8))})
  fun add(s:String,fn:()->Unit){body.addView(button(s,click=fn),LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(7)})}
  add("1 · فتح إعدادات إمكانية الوصول"){try{startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}catch(_:Exception){startActivity(Intent(Settings.ACTION_SETTINGS))}}
  add("2 · تفعيل جلسة HDMI لساعتين"){bridge.edit().putBoolean("armed",true).putLong("armed_since",System.currentTimeMillis()).putBoolean("hdmi_seen",false).apply();status.text="جلسة HDMI جاهزة · انتقل إلى HDMI"}
  add("إيقاف جلسة HDMI"){bridge.edit().putBoolean("armed",false).putBoolean("hdmi_seen",false).apply();status.text="تم إيقاف تحويل الأزرار"}
  add("إعدادات البطارية والطاقة"){try{startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))}catch(_:Exception){startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))}}
  AlertDialog.Builder(this).setView(body).setPositiveButton("إغلاق",null).show()
 }
 override fun onDestroy(){if(::logos.isInitialized)logos.close();Zen4SessionHub.detach(this);super.onDestroy()}
}
