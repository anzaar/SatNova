package com.altaplay.receiver

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import com.satnova.alpha.ChannelLogoStore
import com.satnova.alpha.Zen4Client
import com.satnova.alpha.Zen4SessionHub
import com.satnova.alpha.ZenChannel
import org.json.JSONArray
import java.util.Locale

/** Channel-first controller. Local presentation changes never alter the receiver catalogue. */
class ReceiverActivity : Activity(), Zen4Client.Listener {
 private lateinit var client:Zen4Client
 private lateinit var logos:ChannelLogoStore
 private lateinit var status:TextView
 private lateinit var channelList:GridLayout
 private lateinit var countLabel:TextView
 private lateinit var search:EditText
 private val channels=mutableListOf<ZenChannel>()
 private val renderHandler=Handler(Looper.getMainLooper())
 private var renderQueued=false
 private fun scheduleRender(){
  if(renderQueued)return
  renderQueued=true
  renderHandler.postDelayed({renderQueued=false;render()},180L)
 }
 private val expanded=mutableSetOf<String>()
 private var filter="ALL"
 private var pendingLogo:ZenChannel?=null
 private var pendingPreview:ZenChannel?=null
 private var previewDialog:AlertDialog?=null
 private var previewStatus:TextView?=null
 private var previewVideo:VLCVideoLayout?=null
 private var vlc:LibVLC?=null
 private var vlcPlayer:MediaPlayer?=null
 private var previewUrl=""
 private var previewConfirmed=false
 private var previewChoices:LinearLayout?=null
 private val prefs by lazy{getSharedPreferences("altaplay_receiver_ui",MODE_PRIVATE)}
 private val bridge by lazy{getSharedPreferences("zen4_hdmi_bridge",MODE_PRIVATE)}
 private val families by lazy{ChannelFamilies(prefs)}
 private val ink=0xFF18242D.toInt()
 private val muted=0xFF687680.toInt()
 private val green=0xFF438B73.toInt()
 private val bg=0xEEF0F4F6.toInt()

 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  window.statusBarColor=0xFFE9EEF1.toInt();window.navigationBarColor=0xFFE9EEF1.toInt()
  window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
  window.decorView.setBackgroundColor(bg)
  logos=ChannelLogoStore(applicationContext){scheduleRender()}
  buildUi()
  showDeviceModePrompt()
  client=Zen4SessionHub.attach(this,this,this)
 }
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun gridColumns():Int{val w=resources.displayMetrics.widthPixels/resources.displayMetrics.density;return when{w>=1100->5;w>=780->4;w>=520->3;else->2}}
 private fun addGridCard(view:View){val p=GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED,1f),GridLayout.spec(GridLayout.UNDEFINED,1f)).apply{width=0;height=dp(142);setMargins(dp(4),dp(4),dp(4),dp(4))};channelList.addView(view,p)}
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
  head.addView(ImageView(this).apply{setImageResource(R.drawable.altaplay_receiver_mark);scaleType=ImageView.ScaleType.FIT_CENTER},LinearLayout.LayoutParams(dp(54),dp(54)))
  val titles=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  titles.addView(label("AltaPlay Receiver",24f,ink,true))
  status=label("Recherche du Zen 4…",13f,muted);titles.addView(status)
  head.addView(titles,LinearLayout.LayoutParams(0,-2,1f))
  head.addView(button("⚙ Réglages"){settings()})
  root.addView(head)
  val searchBox=LinearLayout(this).apply{setPadding(dp(10),0,dp(10),0);background=shape(Color.WHITE,0xFFDDE4E8.toInt())}
  search=EditText(this).apply{
   hint="Rechercher une chaîne ou un groupe…";textSize=15f;setTextColor(ink);setHintTextColor(muted)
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
  listOf("الكل" to "ALL","★ المفضلة" to "FAV","TNT" to "TNT","Radio" to "RADIO","＋ Groupe" to "CREATE").forEach{(title,key)->
   controls.addView(button(title){if(key=="CREATE")createGroup() else {filter=key;render()}},LinearLayout.LayoutParams(-2,-2).apply{rightMargin=dp(6)})
  }
  horizontal.addView(controls);root.addView(horizontal,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(9)})
  countLabel=label("القنوات المستلمة فعلياً",15f,ink,true)
  countLabel.setPadding(dp(2),dp(12),0,dp(8));root.addView(countLabel)
  channelList=GridLayout(this).apply{
   columnCount=gridColumns();alignmentMode=GridLayout.ALIGN_BOUNDS;useDefaultMargins=false
  }
  val scroll=ScrollView(this).apply{isFillViewport=true;addView(channelList)}
  root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
  setContentView(root)
 }
 override fun state(connected:Boolean,message:String){status.text=message;status.setTextColor(if(connected)green else 0xFFB17A42.toInt())}
 override fun catalogue(channels:List<ZenChannel>){
  this.channels.clear()
  this.channels.addAll(channels.sortedBy{it.position})
  // Receiver catalogue pages can arrive in bursts. Coalesce them so the
  // entire grid is not destroyed and rebuilt once for every network packet.
  scheduleRender()
 }
 override fun playing(channelId:String){
  channels.firstOrNull{it.id==channelId}?.let{c->
   status.text="القناة الحالية: ${name(c)}"
   if(pendingPreview?.id==channelId && previewUrl.isBlank())requestPreviewStream(c)
  }
 }
 override fun tuneConfirmed(channel:ZenChannel){
  status.text="تم تأكيد تغيير القناة · ${name(channel)}";status.setTextColor(green)
  if(pendingPreview?.id==channel.id)requestPreviewStream(channel)
 }
 override fun tuneFailed(channel:ZenChannel,reason:String){
  status.text="تعذر تأكيد القناة · ${name(channel)}";status.setTextColor(0xFFB45D55.toInt())
  if(pendingPreview?.id==channel.id)previewStatus?.text="تعذر تغيير القناة: $reason"
 }
 override fun streamUrl(channel:ZenChannel,url:String){
  if(pendingPreview?.id!=channel.id)return
  runOnUiThread{
   if(isFinishing||isDestroyed||pendingPreview?.id!=channel.id)return@runOnUiThread
   previewUrl=url;startVlc(url)
  }
 }
 override fun streamFailed(channel:ZenChannel,reason:String){
  if(pendingPreview?.id!=channel.id)return
  runOnUiThread{previewStatus?.text="تعذر جلب البث المباشر: $reason"}
 }
 private fun name(c:ZenChannel)=prefs.getString("name_${c.id}",null)?.takeIf{it.isNotBlank()}?:c.name
 private fun ids(key:String)=prefs.getStringSet(key,emptySet())?.toMutableSet()?:mutableSetOf()
 private fun ordered(list:List<ZenChannel>)=list.sortedBy{it.position}
 private fun render(){
  if(!::channelList.isInitialized)return
  channelList.removeAllViews();channelList.columnCount=gridColumns()
  val fav=ids("favs");val manualTnt=ids("tnt")
  val q=search.text.toString().trim().lowercase(Locale.ROOT)
  val source=when(filter){
   "RADIO"->ordered(channels.filter{it.radio})
   "FAV"->ordered(channels.filter{it.id in fav})
   "TNT"->ordered(channels.filter{it.tnt||it.id in manualTnt||ChannelDescription.tnt(it)})
   else->ordered(channels.filter{!it.radio})
  }.filter{q.isBlank()||name(it).lowercase(Locale.ROOT).contains(q)}
  countLabel.text=when(filter){"FAV"->"المفضلة · ${source.size}";"TNT"->"مجموعة TNT · ${source.size}";"RADIO"->"الإذاعات · ${source.size}";else->"القنوات حسب ترتيب Zen 4 · ${source.size}"}
  if(source.isEmpty()){val empty=label(if(channels.isEmpty())"في انتظار قائمة القنوات من Zen 4…" else "لا توجد قنوات في هذا القسم.",15f,muted).apply{gravity=Gravity.CENTER;setPadding(dp(10),dp(22),dp(10),dp(22))};channelList.addView(empty,GridLayout.LayoutParams(GridLayout.spec(0,1),GridLayout.spec(0,channelList.columnCount)).apply{width=-1;height=dp(100)});return}
  if(filter=="RADIO") source.forEach{addGridCard(channelRow(it))}
  else families.tiles(source).forEach{tile->addGridCard(tileRow(tile))}
 }
 private fun tileRow(tile:ChannelFamilies.Tile):View{
  val c=tile.first
  val row=LinearLayout(this).apply{
   orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER
   setPadding(dp(9),dp(8),dp(10),dp(8));background=shape(Color.WHITE,0xFFDCE4E8.toInt())
   isClickable=true;isFocusable=true
   setOnClickListener{if(tile.members.size>1||tile.key!=null)showFamily(tile) else openPreview(c)}
   setOnLongClickListener{if(tile.key!=null)editGroup(tile) else channelActions(c);true}
  }
  val logo=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER;setPadding(dp(3),dp(3),dp(3),dp(3));background=shape(0xFFF4F6F7.toInt(),0xFFE0E6EA.toInt())}
  row.addView(logo,LinearLayout.LayoutParams(dp(68),dp(68)));logos.bind(logo,c)
  val col=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(4),dp(5),dp(4),0)}
  col.addView(label(tile.label,16f,ink,true))
  val variants=tile.members.joinToString("  ·  "){member->name(member)}
  col.addView(label(if(tile.members.size>1)"${tile.members.size} قنوات / نسخ: $variants" else channelMeta(c),11f,muted))
  row.addView(col,LinearLayout.LayoutParams(-1,0,1f))
  row.addView(label(if(tile.members.size>1)"▦ ${tile.members.size}" else "معاينة",11f,muted,true))
  row.setOnClickListener{if(tile.members.size>1||tile.key!=null)showFamily(tile) else openPreview(c)}
  return row
 }
 private fun channelRow(c:ZenChannel):View{
  val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(9),dp(7),dp(10),dp(7));background=shape(Color.WHITE,0xFFDCE4E8.toInt());isClickable=true;setOnClickListener{openPreview(c)};setOnLongClickListener{channelActions(c);true}}
  val logo=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER;setPadding(dp(3),dp(3),dp(3),dp(3))}
  row.addView(logo,LinearLayout.LayoutParams(dp(64),dp(64)));logos.bind(logo,c)
  val col=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(4),dp(5),dp(4),0)}
  col.addView(label(name(c),15f,ink,true));col.addView(label(channelMeta(c),11f,muted))
  row.addView(col,LinearLayout.LayoutParams(-1,0,1f));row.addView(label("معاينة",11f,muted))
  return row
 }
 private fun channelMeta(c:ZenChannel):String=listOfNotNull(if(c.radio)"RADIO" else "TV",c.definition,c.frequencyMhz?.let{"$it MHz"},if(c.encrypted==true)"Cryptée" else null,if(c.tnt||c.id in ids("tnt")||ChannelDescription.tnt(c))"TNT" else null).joinToString(" · ")
 private fun showFamily(tile:ChannelFamilies.Tile){
  val members=ordered(tile.members)
  val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(12),dp(8),dp(12),dp(8))}
  panel.addView(label("${members.size} قناة · اختر قناة لفتح المعاينة",13f,muted).apply{setPadding(dp(4),dp(3),dp(4),dp(9))})
  val grid=GridLayout(this).apply{columnCount=gridColumns();alignmentMode=GridLayout.ALIGN_BOUNDS;useDefaultMargins=false}
  members.forEach{channel->
   val card=channelRow(channel)
   card.setOnLongClickListener{channelActions(channel);true}
   grid.addView(card,GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED,1f),GridLayout.spec(GridLayout.UNDEFINED,1f)).apply{width=0;height=dp(142);setMargins(dp(4),dp(4),dp(4),dp(4))})
  }
  val scroll=ScrollView(this).apply{addView(grid)}
  panel.addView(scroll,LinearLayout.LayoutParams(-1,dp(360)))
  AlertDialog.Builder(this).setTitle(tile.label).setView(panel)
   .setNeutralButton("تعديل المجموعة"){_,_->editGroup(tile)}
   .setNegativeButton("إغلاق",null).show()
 }
 private fun editGroup(tile:ChannelFamilies.Tile){
  val options=arrayOf("إعادة تسمية المجموعة","إضافة قنوات","إزالة قناة من المجموعة","فصل / حذف المجموعة")
  AlertDialog.Builder(this).setTitle("إدارة مجموعة · ${tile.label}").setItems(options){_,which->when(which){
   0->renameGroup(tile)
   1->addToGroup(tile.key!!)
   2->removeFromGroup(tile)
   3->AlertDialog.Builder(this).setTitle("فصل المجموعة؟").setMessage("ستبقى القنوات في اللائحة الأصلية حسب ترتيب Zen 4.").setPositiveButton("فصل"){_,_->families.ungroup(tile);render()}.setNegativeButton("إلغاء",null).show()
  }}.setNegativeButton("إغلاق",null).show()
 }
 private fun renameGroup(tile:ChannelFamilies.Tile){
  val key=tile.key?:return
  val input=EditText(this).apply{setSingleLine(true);setText(tile.label)}
  AlertDialog.Builder(this).setTitle("إعادة تسمية المجموعة").setView(input).setPositiveButton("حفظ"){_,_->
   if(!families.rename(key,input.text.toString()))Toast.makeText(this,"اسم غير صالح",Toast.LENGTH_SHORT).show()
   render()
  }.setNegativeButton("إلغاء",null).show()
 }
 private fun createGroup(){
  val input=EditText(this).apply{hint="اسم المجموعة";setSingleLine(true)}
  AlertDialog.Builder(this).setTitle("إنشاء مجموعة جديدة").setView(input).setPositiveButton("إنشاء"){_,_->
   val key=families.create(input.text.toString())
   if(key==null)Toast.makeText(this,"اسم غير صالح",Toast.LENGTH_SHORT).show() else addToGroup(key)
  }.setNegativeButton("إلغاء",null).show()
 }
 private fun addToGroup(key:String){
  val choices=ordered(channels.filter{!it.radio})
  AlertDialog.Builder(this).setTitle("إضافة قناة إلى ${families.nameOf(key)}")
   .setItems(choices.map{ "${name(it)} · ${it.position}" }.toTypedArray()){_,index->families.assign(choices[index].id,key);render()}
   .setNegativeButton("إغلاق",null).show()
 }
 private fun removeFromGroup(tile:ChannelFamilies.Tile){
  val members=ordered(tile.members)
  AlertDialog.Builder(this).setTitle("إزالة قناة من ${tile.label}")
   .setItems(members.map{ "${name(it)} · ${channelMeta(it)}" }.toTypedArray()){_,index->families.remove(members[index].id);render()}
   .setNegativeButton("إغلاق",null).show()
 }
 private fun channelActions(c:ZenChannel){
  val fav=c.id in ids("favs");val tnt=c.id in ids("tnt")
  val actions=arrayOf("مشاهدة / معاينة البث المباشر",if(fav)"إزالة من المفضلة" else "إضافة للمفضلة",
   if(tnt)"إزالة من TNT" else "إضافة إلى TNT", "إضافة إلى مجموعة", "إعادة تسمية القناة",
   "إضافة / تغيير الشعار", "حذف الشعار اليدوي")
  AlertDialog.Builder(this).setTitle(name(c)).setItems(actions){_,which->when(which){
   0->openPreview(c)
   1->toggle("favs",c.id);2->toggle("tnt",c.id)
   3->chooseGroup(c)
   4->renameChannel(c)
   5->{pendingLogo=c;pickLogo()}
   6->{logos.removeCustomLogo(c);logos.retryFailed();render()}
  }}.setNegativeButton("إلغاء",null).show()
 }
 private fun chooseGroup(c:ZenChannel){
  val groups=families.keysFor(channels.filter{!it.radio})+families.customKeys()
  val choices=groups.distinctBy{it.first}.toMutableList()
  choices.add("NEW" to "＋ إنشاء مجموعة جديدة")
  AlertDialog.Builder(this).setTitle("اختيار مجموعة · ${name(c)}")
   .setItems(choices.map{it.second}.toTypedArray()){_,index->
    val key=choices[index].first
    if(key=="NEW")createGroupAndAssign(c) else {families.assign(c.id,key);render()}
   }.setNeutralButton("عرض منفرداً"){_,_->families.remove(c.id);render()}
   .setNegativeButton("إلغاء",null).show()
 }
 private fun createGroupAndAssign(c:ZenChannel){
  val input=EditText(this).apply{hint="اسم المجموعة";setSingleLine(true)}
  AlertDialog.Builder(this).setTitle("مجموعة جديدة").setView(input).setPositiveButton("حفظ"){_,_->
   families.create(input.text.toString())?.let{families.assign(c.id,it);render()}
  }.setNegativeButton("إلغاء",null).show()
 }
 private fun renameChannel(c:ZenChannel){
  val input=EditText(this).apply{setSingleLine(true);setText(name(c))}
  AlertDialog.Builder(this).setTitle("تعديل اسم العرض فقط").setView(input).setPositiveButton("حفظ"){_,_->
   prefs.edit().putString("name_${c.id}",input.text.toString().trim()).apply();render()
  }.setNegativeButton("إلغاء",null).show()
 }
 private fun toggle(key:String,id:String){val set=ids(key);if(!set.add(id))set.remove(id);prefs.edit().putStringSet(key,set).apply();render()}
 private fun pickLogo(){try{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="image/*"},701)}catch(_:Exception){Toast.makeText(this,"تعذر فتح معرض الصور",Toast.LENGTH_SHORT).show()}}
 @Deprecated("Compatibility callback")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data)
  if(requestCode!=701||resultCode!=RESULT_OK)return
  val c=pendingLogo?:return;val uri=data?.data?:return
  val ok=try{contentResolver.openInputStream(uri)?.use{logos.importCustomLogo(c,it)}==true}catch(_:Exception){false}
  status.text=if(ok)"تم حفظ الشعار محلياً" else "تعذر حفظ الصورة؛ جرّب PNG أو JPG"
  pendingLogo=null;render()
 }
 private fun openPreview(c:ZenChannel){
  closePlayer()
  previewConfirmed=false
  pendingPreview=c;previewUrl=""
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(14),dp(14),dp(14),dp(12));background=shape(0xFFF3F6F7.toInt(),0,18)}
  val logo=ImageView(this).apply{scaleType=ImageView.ScaleType.FIT_CENTER}
  root.addView(logo,LinearLayout.LayoutParams(dp(76),dp(58)).apply{gravity=Gravity.CENTER})
  logos.bind(logo,c)
  root.addView(label(name(c),18f,ink,true).apply{gravity=Gravity.CENTER;setPadding(0,dp(7),0,dp(5))})
  previewVideo=VLCVideoLayout(this).apply{setBackgroundColor(Color.BLACK);keepScreenOn=true}
  val screenWidthDp=resources.displayMetrics.widthPixels/resources.displayMetrics.density
  val screenHeightDp=resources.displayMetrics.heightPixels/resources.displayMetrics.density
  val videoWidthDp=(screenWidthDp-56f).coerceAtLeast(240f)
  val videoHeightDp=minOf(videoWidthDp*9f/16f,screenHeightDp*0.42f).toInt().coerceAtLeast(120)
  root.addView(previewVideo,LinearLayout.LayoutParams(-1,dp(videoHeightDp)))
  previewStatus=label("تأكيد اختيار القناة من Zen 4…",13f,muted).apply{gravity=Gravity.CENTER;setPadding(0,dp(9),0,dp(9))}
  root.addView(previewStatus)
  root.addView(label("قنوات أخرى · اختر للمعاينة",12f,muted).apply{setPadding(0,dp(5),0,dp(4))})
  val options=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
  previewChoices=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  ordered(channels.filter{!it.radio&&it.id!=c.id}).take(40).forEach{other->previewChoices?.addView(button(name(other)){previewDialog?.dismiss();openPreview(other)},LinearLayout.LayoutParams(-2,-2).apply{rightMargin=dp(6)})}
  options.addView(previewChoices);root.addView(options,LinearLayout.LayoutParams(-1,-2))
  root.addView(label("اضغط OK مرة أخرى من ريموت التلفاز لتأكيد القناة والانتقال إلى HDMI",12f,green,true).apply{gravity=Gravity.CENTER;setPadding(0,dp(9),0,dp(5))})
  val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  actions.addView(button("إغلاق"){previewDialog?.dismiss()},LinearLayout.LayoutParams(-1,-2))
  root.addView(actions)
  previewDialog=AlertDialog.Builder(this).setView(root).create()
  previewDialog?.setOnKeyListener{_,keyCode,event->
   if(event.action==android.view.KeyEvent.ACTION_DOWN&&keyCode in listOf(android.view.KeyEvent.KEYCODE_DPAD_CENTER,android.view.KeyEvent.KEYCODE_ENTER,android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)){
    if(!previewConfirmed){previewConfirmed=true;switchToHdmi()};true
   }else false
  }
  previewDialog?.setOnDismissListener{closePlayer();pendingPreview=null;previewDialog=null;previewStatus=null;previewVideo=null;previewUrl="";previewChoices=null;previewConfirmed=false}
  previewDialog?.show()
  val result=client.tuneDetailed(c)
  when(result){
   Zen4Client.TuneResult.SENT->previewStatus?.text=if(channels.any{it.id==c.id})"أُرسلت commande · انتظار تأكيد Zen 4…" else "في انتظار الاتصال بالريسيفر…"
   Zen4Client.TuneResult.DISCONNECTED->previewStatus?.text="الريسيفر غير متصل بالشبكة"
   Zen4Client.TuneResult.CHANNEL_NOT_FOUND->previewStatus?.text="القناة غير موجودة في كتالوج الريسيفر"
   Zen4Client.TuneResult.SEND_FAILED->previewStatus?.text="فشل إرسال أمر تغيير القناة"
  }
 }
 private fun requestPreviewStream(c:ZenChannel){
  if(pendingPreview?.id!=c.id||previewUrl.isNotBlank())return
  previewStatus?.text="القناة تأكدت · طلب رابط البث المباشر…"
  if(!client.requestLiveStream(c))previewStatus?.text="تعذر طلب البث. تأكد أن Zen 4 متصل وأن القناة هي الحالية."
 }
 private fun startVlc(url:String){
  val view=previewVideo?:return
  try{
   val engine=LibVLC(applicationContext,arrayListOf("--network-caching=1800","--live-caching=1800","--no-video-title-show"))
   vlc=engine
   val player=MediaPlayer(engine);vlcPlayer=player
   player.attachViews(view,null,false,false)
   player.setEventListener{event->runOnUiThread{
    previewStatus?.text=when(event.type){
     MediaPlayer.Event.Playing->"LIVE · الصورة والصوت قيد التشغيل"
     MediaPlayer.Event.Buffering->"تحميل البث المباشر… ${event.buffering.toInt()}%"
     MediaPlayer.Event.EncounteredError->"تعذر تشغيل الفيديو أو الصوت. جرّب إعادة المحاولة."
     MediaPlayer.Event.EndReached->"انتهى البث من الريسيفر"
     else->previewStatus?.text?.toString().orEmpty()
    }
   }}
   val media=Media(engine,Uri.parse(url))
   media.addOption(":network-caching=1800");media.addOption(":live-caching=1800")
   player.media=media;media.release();player.volume=100;player.play()
  }catch(e:Exception){previewStatus?.text="خطأ VLC: ${e.message}";closePlayer()}
  catch(e:UnsatisfiedLinkError){previewStatus?.text="مكتبة VLC غير متوافقة مع هذا الجهاز";closePlayer()}
 }
 private fun closePlayer(){
  try{vlcPlayer?.setEventListener(null)}catch(_:Exception){}
  try{vlcPlayer?.stop()}catch(_:Exception){}
  try{vlcPlayer?.detachViews()}catch(_:Exception){}
  try{vlcPlayer?.release()}catch(_:Exception){}
  try{vlc?.release()}catch(_:Exception){}
  vlcPlayer=null;vlc=null
 }
 private fun switchToHdmi(){
  // This passthrough switch is available only when the controller runs on the TV itself.
  val handled=try{
   val manager=getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
   val inputs=manager?.tvInputList?.filter{it.type==TvInputInfo.TYPE_HDMI}?:emptyList()
   val connected=inputs.filter{try{manager?.getInputState(it.id)==TvInputManager.INPUT_STATE_CONNECTED}catch(_:Exception){false}}
   val hdmi1=inputs.firstOrNull{it.loadLabel(this).toString().replace(Regex("\\s+"),"").equals("HDMI1",true)||it.id.contains("HDMI1",true)||it.id.contains("HDMI_1",true)}
   val target=if(connected.size==1)connected.first() else hdmi1
   if(target!=null){val intent=Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(target.id));if(intent.resolveActivity(packageManager)!=null){startActivity(intent);true}else false}else false
  }catch(_:Exception){false}
  if(!handled)AlertDialog.Builder(this).setTitle("الانتقال إلى HDMI").setMessage("المعاينة تمت داخل التطبيق. جهاز التحكم الحالي لا يتيح تبديل مدخل HDMI عن بُعد من هذا الهاتف. استعمل زر SOURCE / INPUT في التلفاز واختر HDMI 1.").setPositiveButton("حسناً",null).show()
 }
 private fun showDeviceModePrompt(){
  if(prefs.getString("device_mode",null)!=null){applyDeviceMode(prefs.getString("device_mode","tv")!!);return}
  AlertDialog.Builder(this).setTitle("كيف ستستخدم AltaPlay Receiver؟")
   .setMessage("اختر الجهاز لضبط اتجاه الشاشة وحجم الواجهة.")
   .setPositiveButton("التلفاز / Android TV"){_,_->prefs.edit().putString("device_mode","tv").apply();applyDeviceMode("tv")}
   .setNegativeButton("الهاتف"){_,_->prefs.edit().putString("device_mode","phone").apply();applyDeviceMode("phone")}
   .setCancelable(false).show()
 }
 private fun applyDeviceMode(mode:String){requestedOrientation=if(mode=="tv")ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT}
 override fun dispatchKeyEvent(event:android.view.KeyEvent):Boolean{
  if(previewDialog?.isShowing==true&&event.action==android.view.KeyEvent.ACTION_DOWN&&event.keyCode in listOf(android.view.KeyEvent.KEYCODE_DPAD_CENTER,android.view.KeyEvent.KEYCODE_ENTER,android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)){
   if(!previewConfirmed){previewConfirmed=true;switchToHdmi()};return true
  }
  return super.dispatchKeyEvent(event)
 }
 private fun settings(){
  val mode=if(prefs.getString("device_mode","tv")=="phone")"الهاتف" else "التلفاز"
  val modeButton=button("تغيير نمط الجهاز الحالي · $mode"){AlertDialog.Builder(this).setTitle("اختيار الجهاز").setItems(arrayOf("التلفاز / Android TV","الهاتف")){_,i->val m=if(i==0)"tv" else "phone";prefs.edit().putString("device_mode",m).apply();applyDeviceMode(m)}.show()}
  val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(16),dp(18),dp(10))}
  body.addView(modeButton,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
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
 override fun onStop(){
  closePlayer()
  super.onStop()
 }
 override fun onResume(){
  super.onResume()
  if(previewDialog?.isShowing==true&&previewUrl.isNotBlank()&&vlcPlayer==null)startVlc(previewUrl)
 }
 override fun onDestroy(){
  closePlayer()
  if(::logos.isInitialized)logos.close()
  Zen4SessionHub.detach(this)
  super.onDestroy()
 }
}
