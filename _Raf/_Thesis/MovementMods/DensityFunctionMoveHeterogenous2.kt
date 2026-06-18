package _Raf._Thesis.MovementMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*
import java.lang.IllegalStateException
import java.lang.Math.pow
import kotlin.math.sqrt

//class DensityFunctionMoveHeterogenous2(G:NSCLC,dScalar:P,val scalar12:Double=3.6e-2,val scalar8:Double=2.15e-3,val DFunction:(Double)->Double):NSCLCMod(G){
//class DensityFunctionMoveHeterogenous2(G:NSCLC,dScalar:P,val scalar12:Double=1/sqrt(2.0),val scalar8:Double=1/sqrt(3.0),val DFunction:(Double)->Double):NSCLCMod(G){
//class DensityFunctionMoveHeterogenous2(G:NSCLC,dScalar:P,val scalar12:Double=1/2.0,val scalar8:Double=1/3.0,val DFunction:(Double)->Double):NSCLCMod(G){
//class DensityFunctionMoveHeterogenous2(G:NSCLC,dScalar:P,val moveRate:Double,val prolifRate:Double,val DFunction:(Double)->Double):NSCLCMod(G){
    class DensityFunctionMoveHeterogenous2(G:NSCLC,dScalar:P,var scalar12:Double,val DFunction:(Double)->Double):NSCLCMod(G){
//    val scalar12=pow((prolifRate/moveRate),-0.35744)*3
    var scalar6=1-(4*scalar12)
    val iDScalar=G.AddParam(dScalar)
    //val scratch26 = DoubleArray(G.length * 26)
    val scratch18 = DoubleArray(G.length * 18)
    val ds=Grid3Ddouble(G.xDim,G.yDim,G.zDim)
    val tot=G.Total("any")
    init{
        if(scalar6<0)throw IllegalStateException("scalar6 less than 0!: $scalar6")
    }
    override fun StepMove() {
        for(i in ds.indices) ds[i]=tot[i]/G.VOXEL_CAPACITY
        G.IXYZiter {i,x,y,z->
            G.WriteMoveScratch18New(i,x,y,z,scratch18) {i0,i1-> DFunction((ds[i0]+ds[i1])/2)}
        }
        G.ForPops {
            val dScale = it.Var(iDScalar)
            val d6=dScale*scalar6
            val d12=dScale*scalar12
            if (dScale > 0) {
                for (i in it) it.AddMoveN4(i, scratch18,d6,d12)
            }
        }
    }
}