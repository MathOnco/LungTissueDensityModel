package _Raf._Thesis.MovementMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*

class DensityFunctionMove(G:NSCLC, dScalar:P, val DFunction:(Double)->Double):NSCLCMod(G){
    val mooreTick=2
    val iDScalar=G.AddParam(dScalar)
    val scratch6 = DoubleArray(G.length * 6)
    val scratch8 = DoubleArray(G.length * 8)
    val ds=Grid3Ddouble(G.xDim,G.yDim,G.zDim)
    val tot=G.Total("any")
    override fun StepMove() {
        for(i in ds.indices) ds[i]=tot[i]/G.VOXEL_CAPACITY

        if(G.tick%mooreTick==0) G.WriteMoveScratch8Old(scratch8) { i0,i1 -> DFunction((ds[i0]+ds[i1])/2) }
        else G.WriteMoveScratch6Old(scratch6) { i0,i1 -> DFunction((ds[i0]+ds[i1])/2) }
        G.ForPops {
            val dScale = it.Var(iDScalar)
            if (dScale > 0) {
                if (G.tick % mooreTick == 0) for (i in it) it.AddMoveN(i, 8, scratch8, dScale)
                else for (i in it) it.AddMoveN(i, 6, scratch6, dScale)
            }
        }
    }
}