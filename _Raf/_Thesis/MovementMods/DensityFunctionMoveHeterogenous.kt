package _Raf._Thesis.MovementMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*

class DensityFunctionMoveHeterogenous(G:NSCLC,dScalar:P,val scalar6:Double=1.0,val scalar12:Double=1.0,val scalar8:Double=1.0,val DFunction:(Double)->Double):NSCLCMod(G){
    val iDScalar=G.AddParam(dScalar)
    //val scratch26 = DoubleArray(G.length * 26)
    val scratch26 = DoubleArray(G.length * 26)
    val ds=Grid3Ddouble(G.xDim,G.yDim,G.zDim)
    val tot=G.Total("any")
    override fun StepMove() {
        for(i in ds.indices) ds[i]=tot[i]/G.VOXEL_CAPACITY
        for(i in scratch26.indices){
            scratch26[i]=0.0
        }
        G.IXYZiter {i,x,y,z->
            G.WriteMoveScratch26New(i,x,y,z,scratch26) {i0,i1-> DFunction((ds[i0]+ds[i1])/2)}
        }
        G.ForPops {
            val dScale = it.Var(iDScalar)
            if (dScale > 0) {
                for (i in it) it.AddMoveN2(i, scratch26, dScale*scalar6,dScale*scalar12,dScale*scalar8)
            }
        }
    }
}