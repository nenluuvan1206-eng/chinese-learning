#!/bin/bash
set -euo pipefail
mkdir -p dist work/{res/drawable,classes,dex}
cp pho-192.png work/res/drawable/pho.png
cp native/{Main.java,Pho.cs} work/
cd work
cat >AndroidManifest.xml <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="vn.phohoangu.coach" android:versionCode="5" android:versionName="1.4">
<uses-sdk android:minSdkVersion="30" android:targetSdkVersion="35"/>
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.RECORD_AUDIO"/>
<queries><intent><action android:name="android.speech.RecognitionService"/></intent></queries>
<uses-feature android:name="android.hardware.microphone" android:required="false"/>
<application android:theme="@android:style/Theme.Material.NoActionBar" android:icon="@drawable/pho" android:label="Phố Hoa Ngữ 1.4" android:allowBackup="false" android:usesCleartextTraffic="false">
<activity android:name="vn.phohoangu.preview.Main" android:configChanges="orientation|screenSize|keyboardHidden" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>
</application></manifest>
EOF
B=$(ls -d "$ANDROID_HOME"/build-tools/[0-9]* | sort -V | tail -1)
J=$(ls "$ANDROID_HOME"/platforms/android-[0-9][0-9]/android.jar | sort -V | tail -1)
mkdir -p assets
curl -fLsS --retry 3 https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip -o assets/cn.zip
unzip -tq assets/cn.zip
curl -fLsS --retry 3 https://repo.maven.apache.org/maven2/com/alphacephei/vosk-android/0.3.47/vosk-android-0.3.47.aar -o v.aar
curl -fLsS --retry 3 https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.13.0/jna-5.13.0.aar -o j.aar
for name in v j; do unzip -p "$name.aar" classes.jar > "$name.jar"; unzip -oq "$name.aar" 'jni/*/*.so'; done
mv jni lib
ls -l lib/arm64-v8a/
curl -fsSL https://www.apache.org/licenses/LICENSE-2.0.txt -o assets/LICENSE.txt
echo 'Vosk Android 0.3.47 and vosk-model-small-cn-0.22 (Alpha Cephei), JNA 5.13.0 (JNA authors) under Apache 2.0' > assets/NOTICE.txt
"$B/aapt2" compile --dir res -o res.zip
"$B/aapt2" link -A assets -I "$J" --manifest AndroidManifest.xml -o base.apk res.zip
sed -n '/^ static class Pitch {/,/^ }$/p' Main.java | sed '1s/static class/class/' > Pitch.java
cat > CheckPitch.java <<'EOF'
class CheckPitch{
 public static void main(String[] args){
  for(int freq:new int[]{0,90,125,190,255,340}){
   Pitch p=new Pitch();short[] buf=new short[1600];
   for(int i=0;i<buf.length;i++)buf[i]=(short)(4500*Math.sin(2*Math.PI*freq*i/16000));
   p.add(buf,buf.length);int measured=p.hz(0);
   if(Math.abs(freq-measured)>3)throw new AssertionError(freq+" -> "+measured);
   System.out.println("Pitch test "+freq+" -> "+measured);
  }
 }
}
EOF
javac Pitch.java CheckPitch.java && java CheckPitch
javac -source 8 -target 8 -classpath "$J:v.jar:j.jar" -d classes Main.java
"$B/d8" --lib "$J" --min-api 30 --output dex v.jar j.jar classes/vn/phohoangu/preview/*.class
zip -j base.apk dex/classes.dex
zip -qr base.apk lib
"$B/zipalign" -f 4 base.apk aligned.apk
export SIGNPASS=$(openssl rand -hex 24)
keytool -genkeypair -alias preview -keystore preview.jks -storepass:env SIGNPASS -keypass:env SIGNPASS -keyalg RSA -validity 3650 -dname "CN=Pho Hoa Ngu Preview"
"$B/apksigner" sign --ks preview.jks --ks-pass env:SIGNPASS --out ../dist/PhoHoaNgu.apk aligned.apk
"$B/apksigner" verify --verbose ../dist/PhoHoaNgu.apk
"$B/aapt" dump permissions ../dist/PhoHoaNgu.apk | grep android.permission.RECORD_AUDIO
rm -f ../dist/*.idsig
python3 - <<'PY'
import struct
p=open('res/drawable/pho.png','rb').read()
w,h=struct.unpack('>II',p[16:24])
open('pho.ico','wb').write(struct.pack('<HHHBBBBHHII',0,1,1,w%256,h%256,0,0,1,32,len(p),22)+p)
PY
cat >PhoHoaNgu.csproj <<'EOF'
<Project Sdk="Microsoft.NET.Sdk">
<PropertyGroup>
<OutputType>WinExe</OutputType><TargetFramework>net8.0-windows</TargetFramework>
<UseWindowsForms>true</UseWindowsForms><EnableWindowsTargeting>true</EnableWindowsTargeting>
<ApplicationIcon>pho.ico</ApplicationIcon><IncludeNativeLibrariesForSelfExtract>true</IncludeNativeLibrariesForSelfExtract>
<IncludeAllContentForSelfExtract>true</IncludeAllContentForSelfExtract><PublishSingleFile>true</PublishSingleFile><EnableCompressionInSingleFile>true</EnableCompressionInSingleFile>
</PropertyGroup>
<ItemGroup>
<EmbeddedResource Include="assets/cn.zip" LogicalName="pho.cn.zip" />
<EmbeddedResource Include="assets/NOTICE.txt" LogicalName="pho.NOTICE.txt" />
<EmbeddedResource Include="assets/LICENSE.txt" LogicalName="pho.LICENSE.txt" />
<PackageReference Include="Vosk" Version="0.3.38"/>
<PackageReference Include="Microsoft.Web.WebView2" Version="1.0.2903.40" /></ItemGroup>
</Project>
EOF
dotnet restore -r win-x64
mkdir -p voice-native
cp ~/.nuget/packages/vosk/0.3.38/build/lib/win-x64/*.dll voice-native/
sed -i '/<ItemGroup>/a <Content Include="voice-native/*.dll" Link="%(Filename)%(Extension)" CopyToPublishDirectory="Always" ExcludeFromSingleFile="false" />' PhoHoaNgu.csproj
dotnet publish -c Release -r win-x64 --self-contained true -o publish
for dll in libgcc_s_seh-1.dll libwinpthread-1.dll libstdc++-6.dll libvosk.dll; do
 grep -aFq "$dll" publish/PhoHoaNgu.exe || { echo "Missing $dll";exit 1; }
done
cp publish/PhoHoaNgu.exe ../dist/
cd ../dist
file *.exe
sha256sum *.apk *.exe > SHA256.txt