using System;
using System.IO;
using System.IO.Compression;
using System.Text.Json;
using System.Threading.Tasks;
using System.Threading;
using System.Reflection;
using System.Windows.Forms;
using Microsoft.Web.WebView2.WinForms;
using Microsoft.Web.WebView2.Core;
class Pho : Form {
 const string Root="https://nenluuvan1206-eng.github.io/chinese-learning/";
 [STAThread] static void Main(){Application.EnableVisualStyles();Application.Run(new Pho());}
 readonly SemaphoreSlim gate=new SemaphoreSlim(1);
 Vosk.Model model;
 Vosk.VoskRecognizer engine;
 string token;
 void Free(){engine?.Dispose();engine=null;token=null;}
 void InitSpeech(){
  if(model!=null)return;
  var root=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"PhoHoaNgu","Mandarin22");
  var path=Path.Combine(root,"vosk-model-small-cn-0.22");
  Directory.CreateDirectory(root);
  if(!Directory.Exists(path)){
   var tmp=Path.Combine(root,Guid.NewGuid().ToString("N"));
   using var stream=Assembly.GetExecutingAssembly().GetManifestResourceStream("pho.cn.zip");
   ZipFile.ExtractToDirectory(stream,tmp);
   try{Directory.Move(Path.Combine(tmp,"vosk-model-small-cn-0.22"),path);}catch(IOException) when(Directory.Exists(path)){}
   Directory.Delete(tmp,true);
  }
  model=new Vosk.Model(path);
 }
 string Decode(string id,string op,string data){
  if(op=="start"){Free();InitSpeech();engine=new Vosk.VoskRecognizer(model,16000f);engine.SetWords(true);token=id;return "ready";}
  if(token!=id||engine==null)return null;
  if(op=="cancel"){Free();return null;}
  string json;
  if(op=="stop")json=engine.FinalResult();
  else{
   var buf=Convert.FromBase64String(data);
   if(!engine.AcceptWaveform(buf,buf.Length))return engine.PartialResult();
   json=engine.Result();
   using var doc=JsonDocument.Parse(json);
   if(string.IsNullOrWhiteSpace(doc.RootElement.GetProperty("text").GetString()))return null;
  }
  Free();return json;
 }
 async Task Voice(CoreWebView2 core,string message){
  var parts=message.Split('|',4);
  if(parts.Length!=4||!long.TryParse(parts[1],out _)||parts[3].Length>65536)return;
  string id=parts[1],op=parts[2],value=null;
  if(op!="start"&&op!="pcm"&&op!="stop"&&op!="cancel")return;
  await gate.WaitAsync();
  try{
   value=await Task.Run(()=>Decode(id,op,parts[3]));
  }catch(Exception){Free();value="failed";}
  finally{gate.Release();}
  if(value!=null&&!IsDisposed&&core.Source.StartsWith(Root,StringComparison.Ordinal))
    core.PostWebMessageAsJson(JsonSerializer.Serialize(new {phoVoice=id,value}));
 }
 Pho(){
 Text="Phố Hoa Ngữ"; Icon=System.Drawing.Icon.ExtractAssociatedIcon(Application.ExecutablePath);
 Width=1200; Height=820; StartPosition=FormStartPosition.CenterScreen;
 var view=new WebView2{Dock=DockStyle.Fill};
 Controls.Add(view);
 Shown+=async (_,__)=>{try{
 var env=await CoreWebView2Environment.CreateAsync(null,Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"PhoHoaNgu","WebView"));
 await view.EnsureCoreWebView2Async(env);
 var core=view.CoreWebView2;
 core.Settings.UserAgent+=" PhoMicWindows/2 PhoWinCN/1 PhoExcel/1";
 core.Settings.IsStatusBarEnabled=false;
 bool approved=false;
 core.PermissionRequested+=(s,e)=>{
  if(e.PermissionKind!=CoreWebView2PermissionKind.Microphone)return;
  e.SavesInProfile=false;e.State=CoreWebView2PermissionState.Deny;
  if(!core.Source.StartsWith(Root,StringComparison.Ordinal)||!Uri.TryCreate(e.Uri,UriKind.Absolute,out var origin)||origin.GetLeftPart(UriPartial.Authority)!=new Uri(Root).GetLeftPart(UriPartial.Authority))return;
  if(approved){e.State=CoreWebView2PermissionState.Allow;return;}
  var def=e.GetDeferral();
  BeginInvoke(new Action(()=>{
   try{
    if(!IsDisposed&&core.Source.StartsWith(Root,StringComparison.Ordinal)&&MessageBox.Show(this,"Cho phép Phố Hoa Ngữ dùng micro để luyện nói trong phiên này?",Text,MessageBoxButtons.YesNo,MessageBoxIcon.Question)==DialogResult.Yes){
     approved=true;e.State=CoreWebView2PermissionState.Allow;
    }
   }finally{def.Complete();}
  }));
 };
 bool selectingExcel=false;
 core.WebMessageReceived+=async (s,e)=>{
  if(e.WebMessageAsJson=="\"pho-excel-open\"" && !selectingExcel && e.Source.StartsWith(Root,StringComparison.Ordinal) && core.Source==e.Source){
   selectingExcel=true;
   var originPage=e.Source;
   BeginInvoke(new Action(async ()=>{
    void Reply(object data){
     if(!IsDisposed && !view.IsDisposed && core.Source==originPage)
      core.PostWebMessageAsJson(JsonSerializer.Serialize(data));
    }
    try{
     using var picker=new OpenFileDialog{Title="Chọn bảng từ vựng Excel",Filter="Excel (*.xlsx)|*.xlsx",CheckFileExists=true,Multiselect=false,RestoreDirectory=true};
     if(picker.ShowDialog(this)!=DialogResult.OK){Reply(new {phoExcel="cancel"});return;}
     if(!Path.GetExtension(picker.FileName).Equals(".xlsx",StringComparison.OrdinalIgnoreCase))throw new InvalidDataException();
     using var stream=new FileStream(picker.FileName,FileMode.Open,FileAccess.Read,FileShare.ReadWrite);
     if(stream.Length>32*1024*1024){Reply(new {phoExcel="error",error="Tệp lớn hơn 32 MB. Hãy dùng kéo thả."});return;}
     byte[] bytes=new byte[checked((int)stream.Length)];
     await stream.ReadExactlyAsync(bytes.AsMemory());
     Reply(new {phoExcel="file",name=Path.GetFileName(picker.FileName),data=Convert.ToBase64String(bytes)});
    }catch(Exception){Reply(new {phoExcel="error",error="Không đọc được tệp .xlsx. Hãy thử đóng Excel rồi chọn lại."});}
    finally{selectingExcel=false;}
   }));
   return;
  }
  if(approved&&e.Source.StartsWith(Root,StringComparison.Ordinal)&&core.Source.StartsWith(Root,StringComparison.Ordinal)&&e.WebMessageAsJson.StartsWith("\"phoCN|",StringComparison.Ordinal)){
   try{await Voice(core,e.TryGetWebMessageAsString());}catch(Exception){}return;
  }
  if(e.Source.StartsWith(Root,StringComparison.Ordinal)&&e.WebMessageAsJson=="\"pho-mic-settings\""){
   try{System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("ms-settings:privacy-microphone"){UseShellExecute=true});}catch{MessageBox.Show("Mở Cài đặt Windows > Quyền riêng tư > Micro.");}
  }
 };
 core.Settings.AreDefaultContextMenusEnabled=false;
 core.NavigationStarting+=(s,e)=>{if(!e.Uri.StartsWith(Root,StringComparison.Ordinal)){e.Cancel=true;if(e.IsUserInitiated)Open(e.Uri);}};
 core.NewWindowRequested+=(s,e)=>{e.Handled=true;if(e.IsUserInitiated)Open(e.Uri);};
 core.NavigationCompleted+=(s,e)=>{if(!e.IsSuccess&&e.WebErrorStatus!=CoreWebView2WebErrorStatus.OperationCanceled&&MessageBox.Show("Không thể kết nối. Thử lại?",Text,MessageBoxButtons.RetryCancel)==DialogResult.Retry)core.Reload();};
 core.Navigate(Root+"index.html");
 }catch(Exception e){MessageBox.Show("Không thể mở WebView2. "+e.Message,Text);Close();}};
 }
 static void Open(string url){if(Uri.TryCreate(url,UriKind.Absolute,out var u)&&u.Scheme=="https")System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(u.AbsoluteUri){UseShellExecute=true});}
}