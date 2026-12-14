package vn.phohoangu.preview;
import android.app.*;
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
  String token=job;job=null;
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
  Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
  i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
  i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"zh-CN");
  i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Đọc câu tiếng Trung");
  i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS,1);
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
  s.setUserAgentString(s.getUserAgentString()+" PhoMicAndroid/2");
  s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);
  web.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
    if("phomic".equals(req.getUrl().getScheme())){
     if(!validPage()||!req.isForMainFrame()||!req.hasGesture())return true;
     String op=req.getUrl().getHost(),token=req.getUrl().getQueryParameter("id");
     if("settings".equals(op)){
      try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(ActivityNotFoundException ignored){}
     }else if(("check".equals(op)||"speak".equals(op))&&token!=null&&token.matches("[0-9]{1,18}")&&!waiting&&pending==null&&job==null){
      job=token;voice="speak".equals(op);requireMic();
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