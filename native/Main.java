package vn.phohoangu.preview;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.webkit.*;
import android.view.*;
public class Main extends Activity {
 WebView web;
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
  s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);
  web.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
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
  if(code==42&&picker!=null){picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));picker=null;}
 }
 public void onBackPressed(){if(web.canGoBack())web.goBack();else finish();}
}