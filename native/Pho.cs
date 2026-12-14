using System;
using System.IO;
using System.Windows.Forms;
using Microsoft.Web.WebView2.WinForms;
using Microsoft.Web.WebView2.Core;
class Pho : Form {
 const string Root="https://nenluuvan1206-eng.github.io/chinese-learning/";
 [STAThread] static void Main(){Application.EnableVisualStyles();Application.Run(new Pho());}
 Pho(){
 Text="Phố Hoa Ngữ"; Icon=System.Drawing.Icon.ExtractAssociatedIcon(Application.ExecutablePath);
 Width=1200; Height=820; StartPosition=FormStartPosition.CenterScreen;
 var view=new WebView2{Dock=DockStyle.Fill};
 Controls.Add(view);
 Shown+=async (_,__)=>{try{
 var env=await CoreWebView2Environment.CreateAsync(null,Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"PhoHoaNgu","WebView"));
 await view.EnsureCoreWebView2Async(env);
 var core=view.CoreWebView2;
 core.Settings.UserAgent+=" PhoMicWindows/2";
 core.Settings.IsStatusBarEnabled=false;
 bool approved=false;
 core.PermissionRequested+=(s,e)=>{
  if(e.PermissionKind!=CoreWebView2PermissionKind.Microphone)return;
  e.State=CoreWebView2PermissionState.Deny;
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
 core.WebMessageReceived+=(s,e)=>{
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