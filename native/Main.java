package vn.phohoangu.preview;
import android.app.*;
import android.media.*;
import java.io.*;
import android.speech.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.webkit.*;
import android.view.*;
public class Main extends Activity {
 WebView web;
 static final String MIC=android.Manifest.permission.RECORD_AUDIO;
 PermissionRequest pending;
 boolean waiting,voice;
 String job;
 boolean validPage(){return web!=null&&web.getUrl()!=null&&web.getUrl().startsWith(BASE)&&!isFinishing()&&!isDestroyed();}
 boolean trusted(PermissionRequest req){
  Uri u=req.getOrigin();
  return validPage()&&"https".equals(u.getScheme())&&"nenluuvan1206-eng.github.io".equals(u.getHost())&&(u.getPort()==-1||u.getPort()==443)&&java.util.Arrays.asList(req.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
 }
 void reply(String state,String text){
  if(job==null)return;
  emit(state,text);job=null;release();
 }
 void emit(String state,String text){
  String token=job;
  if(validPage())web.evaluateJavascript("window.dispatchEvent(new CustomEvent('phoNativeMic',{detail:{token:'"+token+"',state:'"+state+"',text:"+org.json.JSONObject.quote(text)+"}}))",null);
 }
 void requireMic(){
  if(checkSelfPermission(MIC)==android.content.pm.PackageManager.PERMISSION_GRANTED){complete(true);return;}
  waiting=true;requestPermissions(new String[]{MIC},93);
 }
 public void onRequestPermissionsResult(int code,String[] names,int[] grants){
  super.onRequestPermissionsResult(code,names,grants);
  if(code!=93)return;
  waiting=false;complete(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);
 }
 void complete(boolean allowed){
  PermissionRequest p=pending;pending=null;
  if(p!=null){
   if(allowed&&trusted(p))p.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else p.deny();
   return;
  }
  if(job==null)return;
  if(!allowed||!validPage()){reply("not-allowed","");return;}
  if(!voice){reply("ready","");return;}
  if(web.getSettings().getUserAgentString().contains("PhoLocal/1")){local=new Local(job);local.start();}else systemSpeech();
 }
 volatile Local local;
 org.vosk.Model model;
 synchronized org.vosk.Model loadModel() throws Exception{
  if(model!=null)return model;
  File dir=new File(getFilesDir(),"cn22");
  if(!dir.isDirectory()){
   File tmp=new File(getFilesDir(),"unpacking");
   try(java.util.zip.ZipInputStream zip=new java.util.zip.ZipInputStream(getAssets().open("cn.zip"))){
    java.util.zip.ZipEntry e;byte[] buf=new byte[65536];
    while((e=zip.getNextEntry())!=null){
     if(e.isDirectory())continue;
     File out=new File(tmp,e.getName());
     if(!out.getCanonicalPath().startsWith(tmp.getCanonicalPath()+"/"))throw new IOException();
     out.getParentFile().mkdirs();
     try(FileOutputStream w=new FileOutputStream(out)){
      int n;while((n=zip.read(buf))>0)w.write(buf,0,n);
     }
    }
   }
   if(!tmp.renameTo(dir))throw new IOException();
  }
  return model=new org.vosk.Model(new File(dir,"vosk-model-small-cn-0.22").getPath());
 }
 class Local extends Thread{
  final String token;volatile boolean stopNow;
  Local(String t){token=t;}
  void post(String state,String value,boolean done){
   runOnUiThread(()->{if(local!=this||!token.equals(job))return;
    if(done)reply(state,value);else emit(state,value);
   });
  }
  public void run(){
   AudioRecord mic=null;org.vosk.Recognizer rec=null;
   String finalText="",error="local-failed";
   try{
    post("loading","",false);
    rec=new org.vosk.Recognizer(loadModel(),16000f);
    if(local!=this)return;
    error="audio-capture";
    int size=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(size,32000));
    mic.startRecording();
    if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
    post("listening","",false);
    short[] data=new short[1600];String last="";boolean speech=false;int quiet=0;
    for(int frame=0;frame<245&&local==this&&!stopNow;frame++){
     int n=mic.read(data,0,data.length);if(n<=0)throw new IOException();
     double power=0;for(int k=0;k<n;k++)power+=(double)data[k]*data[k];
     double rms=Math.sqrt(power/n);
     post("level",String.valueOf(Math.min(10,Math.log10(1+rms)*4-5)),false);
     if(rms>220){quiet=0;if(!speech){speech=true;post("speaking","",false);}}else quiet+=n;
     if(rec.acceptWaveForm(data,n)){
      String text=new org.json.JSONObject(rec.getResult()).optString("text","").replace(" ","");
      if(!text.isEmpty()){finalText=text;break;}
     }else{
      String t=new org.json.JSONObject(rec.getPartialResult()).optString("partial","").replace(" ","");
      if(!t.isEmpty()&&!t.equals(last)){last=t;post("partial",t,false);}
     }
     if(!last.isEmpty()&&quiet>20800)break;
     if(last.isEmpty()&&frame>100)break;
    }
    if(local!=this)return;
    mic.stop();post("processing","",false);
    if(finalText.isEmpty())finalText=new org.json.JSONObject(rec.getFinalResult()).optString("text","").replace(" ","");
    error="no-speech";
   }catch(SecurityException e){error="not-allowed";}catch(Exception|LinkageError e){android.util.Log.w("Pho","Speech unavailable",e);}
   finally{if(mic!=null)mic.release();if(rec!=null)rec.close();}
   post(finalText.isEmpty()?error:"result",finalText,true);
  }
 }
 void systemSpeech(){
  Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
  i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
  i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"zh-CN");
  i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Đọc câu tiếng Trung");
  i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS,1);
  i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
  emit("opening","");
  try{
   if(SpeechRecognizer.isRecognitionAvailable(this)){
    engine=SpeechRecognizer.createSpeechRecognizer(this);
    engine.setRecognitionListener(new Listener(job,i));
    engine.startListening(i);return;
   }
  }catch(RuntimeException e){release();}
  external(i);
 }
 SpeechRecognizer engine;
 void release(){
  local=null;
  if(engine!=null){SpeechRecognizer old=engine;engine=null;old.destroy();}
 }
 class Listener implements RecognitionListener {
  final String key;final Intent intent;long tick;
  Listener(String k,Intent i){key=k;intent=i;}
  boolean active(){return key.equals(job)&&engine!=null;}
  void send(String s,String t){if(active())emit(s,t);}
  public void onReadyForSpeech(Bundle b){send("listening","");}
  public void onBeginningOfSpeech(){send("speaking","");}
  public void onEndOfSpeech(){send("processing","");}
  public void onRmsChanged(float n){long now=SystemClock.elapsedRealtime();if(now-tick>=80){tick=now;send("level",String.valueOf(n));}}
  public void onBufferReceived(byte[] b){}
  public void onEvent(int e,Bundle b){}
  String first(Bundle b){
   java.util.ArrayList<String> hits=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
   return hits==null||hits.isEmpty()||hits.get(0)==null?"":hits.get(0);
  }
  public void onPartialResults(Bundle b){String t=first(b);if(!t.isEmpty())send("partial",t);}
  public void onResults(Bundle b){if(active()){String t=first(b);reply(t.isEmpty()?"no-speech":"result",t);}}
  public void onError(int e){
   if(!active())return;
   switch(e){
    case 1:case 2:case 4:reply("network","");break;
    case 3:case 8:reply("audio-capture","");break;
    case 6:case 7:reply("no-speech","");break;
    case 9:reply("not-allowed","");break;
    case 12:case 13:reply("language","");break;
    default:release();external(intent);
   }
  }
 }
 protected void onStop(){if(local!=null||engine!=null)reply("cancelled","");super.onStop();}
 protected void onDestroy(){job=null;release();super.onDestroy();}
 void external(Intent i){
  emit("external","");
  try{startActivityForResult(i,94);}catch(ActivityNotFoundException|SecurityException e){reply("unsupported","");}
 }
 ValueCallback<Uri[]> picker;
 static final String BASE="https://nenluuvan1206-eng.github.io/chinese-learning/";
 public void onCreate(Bundle state){
  super.onCreate(state);
  web=new WebView(this);
  setContentView(web);
  web.setOnApplyWindowInsetsListener((v,i)->{
   android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   v.setPadding(b.left,b.top,b.right,b.bottom);return i;
  });
  WebSettings s=web.getSettings();
  s.setUserAgentString(s.getUserAgentString()+" PhoMicAndroid/3 PhoLocal/1");
  s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);
  web.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
    if("phomic".equals(req.getUrl().getScheme())){
     if(!validPage()||!req.isForMainFrame())return true;
     String op=req.getUrl().getHost(),token=req.getUrl().getQueryParameter("id");
     if(token!=null&&token.equals(job)&&"cancel".equals(op)){job=null;release();return true;}
     if(!req.hasGesture())return true;
     if(token!=null&&token.equals(job)&&"stop".equals(op)&&local!=null){local.stopNow=true;return true;}
     if(token!=null&&token.equals(job)&&"stop".equals(op)&&engine!=null){engine.stopListening();return true;}
     if("settings".equals(op)){
      try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(ActivityNotFoundException ignored){}
     }else if(("check".equals(op)||"speak".equals(op))&&token!=null&&token.matches("[0-9]{1,18}")&&!waiting&&pending==null&&job==null){
      job=token;emit("opening","");web.postDelayed(()->{if(token.equals(job))reply("timeout","");},45000);voice="speak".equals(op);requireMic();
     }
     return true;
    }
    if(!req.isForMainFrame()||req.getUrl().toString().startsWith(BASE))return false;
    if(req.hasGesture()&&"https".equals(req.getUrl().getScheme())){
     try{startActivity(new Intent(Intent.ACTION_VIEW,req.getUrl()));}catch(ActivityNotFoundException ignored){}
    }
    return true;
   }
   public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError error){
    if(req.isForMainFrame()&&!isFinishing()){
     v.setVisibility(View.INVISIBLE);
     new AlertDialog.Builder(Main.this).setMessage("Không thể mở Phố Hoa Ngữ. Hãy kiểm tra kết nối mạng.").setCancelable(false)
     .setPositiveButton("Thử lại",(d,i)->{v.setVisibility(View.VISIBLE);v.loadUrl(BASE+"index.html");})
     .setNegativeButton("Thoát",(d,i)->finish()).show();
    }
   }
  });
  web.setWebChromeClient(new WebChromeClient(){
   public void onPermissionRequest(PermissionRequest p){
    if(!trusted(p)||pending!=null||job!=null||waiting){p.deny();return;}
    pending=p;requireMic();
   }
   public void onPermissionRequestCanceled(PermissionRequest p){if(p==pending)pending=null;}
   public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){
    if(picker!=null)picker.onReceiveValue(null);
    picker=cb;
    try{startActivityForResult(params.createIntent(),42);}catch(ActivityNotFoundException e){picker=null;cb.onReceiveValue(null);}
    return true;
   }
  });
  web.loadUrl(BASE+"index.html");
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code==94){
   java.util.ArrayList<String> hits=result==RESULT_OK&&data!=null?data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS):null;
   if(hits!=null&&!hits.isEmpty()&&hits.get(0)!=null)reply("result",hits.get(0));else reply("no-speech","");
   return;
  }
  if(code==42&&picker!=null){picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));picker=null;}
 }
 public void onBackPressed(){if(web.canGoBack())web.goBack();else finish();}
}