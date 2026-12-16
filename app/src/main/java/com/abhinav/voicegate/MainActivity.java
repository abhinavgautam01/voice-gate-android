package com.abhinav.voicegate;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.*;
import android.os.*;
import android.text.InputType;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.*;
import android.widget.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final String MODEL="speaker.onnx", KEY="voicegate-template-v1";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<float[]> enrollment=new ArrayList<>();
    private final ArrayList<Button> controls=new ArrayList<>();
    private TextView status,reply;
    private EditText endpoint, token;
    private Switch forward, speak;
    private TextToSpeech tts;
    private boolean localVoiceReady=false;
    private volatile boolean visible=false;
    private boolean busy=false;
    private volatile int epoch=0;
    private SpeakerEmbeddingExtractor extractor;
    private Runnable credentialAction;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        Window w=getWindow(); w.setStatusBarColor(Color.rgb(22,36,53)); w.setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView screen=new ScrollView(this);
        LinearLayout col=new LinearLayout(this); col.setOrientation(1);
        int pd=(int)(23*getResources().getDisplayMetrics().density);
        col.setPadding(pd,pd+24,pd,pd+24); screen.addView(col); setContentView(screen);
        TextView title=label("Voice Gate",30); col.addView(title);
        col.addView(label("On-device speaker check · Prototype",15));
        col.addView(label("Set a phone screen lock, then record three 5-second samples. Speak naturally throughout each sample. No recordings are saved. This filter can be fooled and is not identity verification.",15));
        button(col,"Record enrollment sample",()->needMic(()->{if(enrollment.isEmpty())confirmDevice(()->record(true));else record(true);}));
        button(col,"Record and check my voice",()->needMic(()->record(false)));
        button(col,"Delete enrolled voice",()->confirmDevice(this::deleteTemplate));
        status=label("Ready. Offline mode is on.",17);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);col.addView(status);
        forward=new Switch(this);forward.setText("Send matching audio to my HTTPS assistant");forward.setChecked(false);col.addView(forward);
        speak=new Switch(this);speak.setText("Read replies aloud using an offline phone voice");col.addView(speak);speak.setEnabled(false);
        tts=new TextToSpeech(this,code->new Handler(Looper.getMainLooper()).post(()->initVoice(code)));
        endpoint=new EditText(this);endpoint.setSingleLine();endpoint.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);endpoint.setHint("https://your-server.example/voice");col.addView(endpoint);
        token=new EditText(this);token.setSaveEnabled(false);token.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);token.setSingleLine();token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);token.setHint("Endpoint access token");col.addView(token);
        col.addView(label("Optional. Only audio that passes the local check can be sent. Use a server you control. Keep this off for a fully offline test.",14));
        reply=label("",16);col.addView(reply);
    }
    private TextView label(String s,float size){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setPadding(0,9,0,9);return v;}
    private void button(LinearLayout l,String s,Runnable action){Button b=new Button(this);b.setText(s);b.setOnClickListener(v->action.run());controls.add(b);l.addView(b);}
    @Override protected void onResume(){super.onResume();visible=true;}
    @Override protected void onPause(){visible=false;epoch++;if(tts!=null)tts.stop();super.onPause();}
    @Override protected void onStop(){enrollment.clear();super.onStop();}
    @Override protected void onDestroy(){worker.shutdown();if(tts!=null){tts.shutdown();tts=null;}super.onDestroy();}
    private void initVoice(int code){
        if(code!=TextToSpeech.SUCCESS||tts==null||tts.getVoices()==null)return;
        Voice picked=null;
        for(Voice v:tts.getVoices())if(v!=null&&!v.isNetworkConnectionRequired()&&v.getLocale().getLanguage().equals("en")){
            if(picked==null||v.getLocale().equals(Locale.getDefault()))picked=v;
        }
        localVoiceReady=picked!=null&&tts.setVoice(picked)==TextToSpeech.SUCCESS;
        speak.setEnabled(localVoiceReady);
    }
    private void needMic(Runnable r){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)r.run();
        else{requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},101);status.setText("Allow microphone access, then tap Record again.");}
    }
    private void confirmDevice(Runnable r){
        KeyguardManager km=getSystemService(KeyguardManager.class);
        if(km==null||!km.isDeviceSecure()){status.setText("Set up a PIN, pattern, or password in Android first.");return;}
        Intent intent=km.createConfirmDeviceCredentialIntent("Confirm screen lock","Protect voice enrollment and deletion.");
        if(intent==null){status.setText("Device confirmation is unavailable.");return;}
        credentialAction=r;startActivityForResult(intent,108);
    }
    @Override protected void onActivityResult(int req,int code,Intent data){super.onActivityResult(req,code,data);if(req==108){Runnable r=credentialAction;credentialAction=null;if(code==RESULT_OK&&r!=null)new Handler(Looper.getMainLooper()).post(()->{getWindow().getDecorView().post(r);});}}
    private File template(){return new File(getNoBackupFilesDir(),"speaker.v1");}
    private SecretKey key(boolean create)throws Exception{
        KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);
        Key old=k.getKey(KEY,null);
        if(old instanceof SecretKey)return (SecretKey)old;
        if(!create)throw new GeneralSecurityException("Enrollment key missing");
        KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new android.security.keystore.KeyGenParameterSpec.Builder(KEY,3).setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build());
        return g.generateKey();
    }
    private void save(float[] e)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));
        ByteBuffer b=ByteBuffer.allocate(e.length*4);for(float x:e)b.putFloat(x);
        byte[] raw=b.array();
        android.util.AtomicFile file=new android.util.AtomicFile(template());FileOutputStream out=file.startWrite();
        try{out.write(c.getIV());out.write(c.doFinal(raw));file.finishWrite(out);}catch(Exception ex){file.failWrite(out);throw ex;}finally{Arrays.fill(raw,(byte)0);}
    }
    private float[] load()throws Exception{
        byte[] data=new android.util.AtomicFile(template()).readFully();if(data.length<36||data.length>4096)throw new IOException("Invalid enrollment");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,data,0,12));
        byte[] raw=c.doFinal(data,12,data.length-12);
        try{if(raw.length%4!=0)throw new IOException("Invalid enrollment");ByteBuffer b=ByteBuffer.wrap(raw);float[] v=new float[raw.length/4];for(int i=0;i<v.length;i++)v[i]=b.getFloat();return Gate.unit(v);}finally{Arrays.fill(raw,(byte)0);}
    }
    private void deleteTemplate(){
        enrollment.clear();new android.util.AtomicFile(template()).delete();
        try{KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);k.deleteEntry(KEY);status.setText("Voice enrollment deleted.");}
        catch(Exception ex){status.setText("Enrollment file removed; key deletion was not verified.");}
        reply.setText("");
    }
    private void record(boolean enroll){
        if(busy||!visible)return;
        if(!enroll&&!template().exists()){status.setText("Enroll your voice first.");return;}
        final String url=(!enroll&&forward.isChecked())?endpoint.getText().toString().trim():null;
        final String accessToken=token.getText().toString().trim();
        if(url!=null&&(!valid(url)||!accessToken.matches("[A-Za-z0-9_.~-]{32,256}"))){status.setText("Enter a valid HTTPS endpoint and its access token first.");return;}
        final int current=epoch;
        setBusy(true);reply.setText("");status.setText("Recording for five seconds. Start speaking now.");
        worker.submit(()->{
            short[] pcm=null;
            try{
                pcm=capture(current);
                int mid=pcm.length/2;
                if(!Gate.usable(pcm,0,mid)||!Gate.usable(pcm,mid,pcm.length))throw new IOException("Sample too quiet, clipped, or too short. Speak throughout both halves.");
                float[] all=embed(pcm,0,pcm.length);
                if(enroll){
                    runOnUiThread(()->{if(visible&&current==epoch)acceptEnrollment(all);else Arrays.fill(all,0f);setBusy(false);});
                    return;
                }
                float[] owner=load(),first=embed(pcm,0,mid),second=embed(pcm,mid,pcm.length);
                boolean match=Gate.allows(owner,all,first,second);
                double score=Math.min(Gate.match(owner,all),Math.min(Gate.match(owner,first),Gate.match(owner,second)));
                if(!match){result("Voice did not match. Nothing sent.",score,null,current);return;}
                if(url==null){result("Voice matched. Offline test only; nothing sent.",score,null,current);return;}
                if(!visible||current!=epoch)throw new IOException("Recording canceled.");
                String answer=ask(url,accessToken,pcm,current);result("Voice matched. Audio sent to your endpoint.",score,answer,current);
            }catch(Exception|LinkageError e){
                runOnUiThread(()->{if(current==epoch&&visible)status.setText(e instanceof LinkageError?"Speaker model unavailable for this device. No audio sent.":e.getMessage()==null?"Could not complete the check.":e.getMessage());setBusy(false);});
            }finally{if(pcm!=null)Arrays.fill(pcm,(short)0);}
        });
    }
    private void acceptEnrollment(float[] emb){
        for(float[] v:enrollment)if(Gate.match(v,emb)<Gate.MIN_ENROLL_MATCH){
            enrollment.clear();status.setText("Samples were inconsistent. Start again in a quiet room.");return;
        }
        enrollment.add(emb);
        if(enrollment.size()<3){status.setText("Sample "+enrollment.size()+" of 3 recorded. Record another.");return;}
        try{float[] a=new float[emb.length];for(float[] f:enrollment)for(int i=0;i<a.length;i++)a[i]+=f[i];save(Gate.unit(a));status.setText("Voice enrolled. Try an offline check.");}
        catch(Exception e){status.setText("Could not save enrollment. Try again.");}finally{enrollment.clear();}
    }
    private short[] capture(int at)throws Exception{
        int min=AudioRecord.getMinBufferSize(Gate.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(min<=0)throw new IOException("This device did not offer the required microphone format.");
        short[] samples=new short[Gate.RATE*Gate.SECONDS];
        AudioRecord rec=new AudioRecord(MediaRecorder.AudioSource.MIC,Gate.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,6400));
        try{if(rec.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone unavailable.");rec.startRecording();int off=0;
            while(off<samples.length){if(!visible||epoch!=at)throw new IOException("Recording canceled.");int n=rec.read(samples,off,Math.min(640,samples.length-off));if(n<=0)throw new IOException("Microphone read failed.");off+=n;}
            return samples;
        }catch(Exception e){Arrays.fill(samples,(short)0);throw e;}finally{if(rec.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)rec.stop();rec.release();}
    }
    private float[] embed(short[] pcm,int from,int to)throws Exception{
        if(extractor==null)extractor=new SpeakerEmbeddingExtractor(getAssets(),new SpeakerEmbeddingExtractorConfig(MODEL,2,false,"cpu"));
        OnlineStream s=extractor.createStream();float[] f=new float[to-from];
        try{for(int i=0;i<f.length;i++)f[i]=pcm[from+i]/32768f;s.acceptWaveform(f,Gate.RATE);s.inputFinished();if(!extractor.isReady(s))throw new IOException("Not enough speech to check.");return Gate.unit(extractor.compute(s));}
        finally{Arrays.fill(f,0);s.release();}
    }
    private static boolean valid(String value){
        try{URI u=new URI(value);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&u.getFragment()==null&&u.getQuery()==null;}catch(Exception e){return false;}
    }
    private String ask(String url,String accessToken,short[] pcm,int at)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");
        c.setConnectTimeout(9000);c.setReadTimeout(15000);c.setDoOutput(true);c.setRequestProperty("Content-Type","audio/wav");c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer "+accessToken);
        byte[] body=Gate.wav(pcm);c.setFixedLengthStreamingMode(body.length);
        try {
            if(!visible||epoch!=at)throw new IOException("Recording canceled.");
            try(OutputStream os=c.getOutputStream()){if(!visible||epoch!=at)throw new IOException("Request canceled.");os.write(body);}
            if(c.getResponseCode()!=200)throw new IOException("Assistant endpoint returned HTTP "+c.getResponseCode()+".");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1){if(out.size()+n>65536)throw new IOException("Assistant reply too large.");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getString("reply");
            }
        }finally{Arrays.fill(body,(byte)0);c.disconnect();}
    }
    private void result(String label,double score,String answer,int at){runOnUiThread(()->{if(visible&&epoch==at){status.setText(String.format(Locale.ROOT,"%s (score %.2f)",label,score));if(answer!=null){reply.setText(answer);if(localVoiceReady&&tts!=null&&speak.isChecked())tts.speak(answer.substring(0,Math.min(3500,answer.length())),TextToSpeech.QUEUE_FLUSH,null,"voice-gate-result");}}setBusy(false);});}
    private void setBusy(boolean now){busy=now;for(Button b:controls)b.setEnabled(!now);forward.setEnabled(!now);endpoint.setEnabled(!now);token.setEnabled(!now);}
}
