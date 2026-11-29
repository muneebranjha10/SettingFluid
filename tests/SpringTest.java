package com.s23hype.settingfluid;
public final class SpringTest {
  public static void main(String[] args) {
    for(double z:new double[]{.48,.75,.92}) {
      Spring a=new Spring(),b=new Spring();
      for(int i=0;i<30;i++) a.advance(30,1./60,3.4,z);
      for(int i=0;i<60;i++) b.advance(30,1./120,3.4,z);
      if(Math.abs(a.x-b.x)>1e-8 || Math.abs(a.v-b.v)>1e-8) throw new AssertionError("Refresh-rate mismatch");
      for(int i=0;i<120;i++) a.advance(0,1./60,3.4,z);
      if(Math.abs(a.x)>.01 || Math.abs(a.v)>.05)throw new AssertionError("Spring failed to settle");
    }
    Spring elastic=new Spring();boolean overshot=false;
    for(int i=0;i<120;i++){elastic.advance(30,1./120,3.4,.48);overshot|=elastic.x>30.5;}
    if(!overshot)throw new AssertionError("Elastic profile must overshoot");
    System.out.println("Spring tests passed");
  }
}