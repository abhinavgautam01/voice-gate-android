package com.abhinav.voicegate;
public final class GateTest {
 public static void main(String[] args){
  float[] a=Gate.unit(new float[]{3,4}), b=Gate.unit(new float[]{4,-3});
  if(!Gate.allows(a,a,a,a)||Gate.allows(null,a,a,a)||Gate.allows(a,a,b,a)||Gate.allows(a,new float[]{Float.NaN,0},a,a))throw new AssertionError("gate");
  short[] pcm=new short[80000];if(Gate.usable(pcm,0,40000))throw new AssertionError("silence");
  java.util.Arrays.fill(pcm,(short)400);if(!Gate.usable(pcm,0,40000))throw new AssertionError("energy");
  byte[] wav=Gate.wav(pcm);if(wav.length!=160044||wav[0]!='R'||wav[8]!='W')throw new AssertionError("wave");
  System.out.println("Gate host tests passed");
 }
}
