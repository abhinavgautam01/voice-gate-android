package com.abhinav.voicegate;
import java.io.*;
import java.nio.*;
final class Gate {
    static final int RATE=16000, SECONDS=5;
    static final double THRESHOLD=0.70, MIN_ENROLL_MATCH=0.60;
    static float[] unit(float[] input) {
        if(input==null||input.length<2) throw new IllegalArgumentException("Invalid voice sample");
        double sum=0; for(float x:input) { if(!Float.isFinite(x)) throw new IllegalArgumentException("Invalid voice sample"); sum+=(double)x*x; }
        if(!Double.isFinite(sum)||sum<1e-12) throw new IllegalArgumentException("Empty voice sample");
        float[] v=new float[input.length]; double n=Math.sqrt(sum);
        for(int i=0;i<v.length;i++) v[i]=(float)(input[i]/n);
        return v;
    }
    static double match(float[] a,float[] b) {
        if(a==null||b==null||a.length!=b.length) return -1;
        double n=0; for(int i=0;i<a.length;i++) n+=(double)a[i]*b[i];
        return Double.isFinite(n)?n:-1;
    }
    static boolean allows(float[] reference,float[] whole,float[] first,float[] second) {
        return match(reference,whole)>=THRESHOLD && match(reference,first)>=THRESHOLD && match(reference,second)>=THRESHOLD;
    }
    static boolean usable(short[] pcm,int begin,int end) {
        int active=0, frames=0, peak=0;
        for(int off=begin;off+320<=end;off+=320) {
            double sq=0;
            for(int i=off;i<off+320;i++){int x=pcm[i];peak=Math.max(peak,Math.abs(x));sq+=(double)x*x;}
            if(Math.sqrt(sq/320)>250) active++; frames++;
        }
        return frames>0 && active>=Math.max(30,frames/5) && peak<32767;
    }
    static byte[] wav(short[] pcm) {
        ByteBuffer b=ByteBuffer.allocate(44+pcm.length*2).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{82,73,70,70}).putInt(36+pcm.length*2).put(new byte[]{87,65,86,69,102,109,116,32}).putInt(16)
         .putShort((short)1).putShort((short)1).putInt(RATE).putInt(RATE*2).putShort((short)2).putShort((short)16)
         .put(new byte[]{100,97,116,97}).putInt(pcm.length*2);
        for(short x:pcm)b.putShort(x);
        return b.array();
    }
}
