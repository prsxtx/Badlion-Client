package org.badlion.titans.geometry;

import java.util.ArrayDeque;
import java.util.Deque;

/** CPU model transforms used by the original articulated pet geometry. Column-major, post-multiplied. */
public final class PoseStack {
    private double[] matrix=identity();
    private final Deque<double[]> stack=new ArrayDeque<>();
    public void pushPose(){if(stack.size()>=64)throw new IllegalStateException("Model transform depth");stack.push(matrix.clone());}
    public void popPose(){matrix=stack.pop();}
    public void translate(double x,double y,double z){double[] next=identity();next[12]=x;next[13]=y;next[14]=z;multiply(next);}
    public void scale(double x,double y,double z){double[] next=identity();next[0]=x;next[5]=y;next[10]=z;multiply(next);}
    public void mulPose(Axis.Rotation rotation){double angle=rotation.radians(),c=Math.cos(angle),s=Math.sin(angle);double[] next=identity();switch(rotation.axis()){
        case XP -> {next[5]=c;next[6]=s;next[9]=-s;next[10]=c;}
        case YP -> {next[0]=c;next[2]=-s;next[8]=s;next[10]=c;}
        case ZP -> {next[0]=c;next[1]=s;next[4]=-s;next[5]=c;}
    }multiply(next);}
    public Vec3 transform(Vec3 v){return new Vec3(matrix[0]*v.x+matrix[4]*v.y+matrix[8]*v.z+matrix[12],matrix[1]*v.x+matrix[5]*v.y+matrix[9]*v.z+matrix[13],matrix[2]*v.x+matrix[6]*v.y+matrix[10]*v.z+matrix[14]);}
    private void multiply(double[] b){double[] a=matrix,out=new double[16];for(int col=0;col<4;col++)for(int row=0;row<4;row++)for(int k=0;k<4;k++)out[col*4+row]+=a[k*4+row]*b[col*4+k];matrix=out;}
    private static double[] identity(){return new double[]{1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1};}
}
