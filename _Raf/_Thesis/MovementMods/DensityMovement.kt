package _Raf._Thesis.MovementMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*
import _Raf._Thesis.GeneralMods.CapacityCalc

class DensityMovement(G:NSCLC, dScalar:P,val capCalc:CapacityCalc, val DFunction:(cap:Double)->Double):NSCLCMod(G) {
    val iDScalar = G.AddParam(dScalar)
    val scratch6 = DoubleArray(G.length * 6)
    val scratch18 = DoubleArray(G.length * 18)
    val tot = G.Total("any")
    override fun StepMove() {
        capCalc.Update()
        if(G.tick%5==0) G.WriteMoveScratch18(scratch18) { i -> DFunction(1.0-capCalc[i]) }
        else G.WriteMoveScratch6(scratch6) { i -> DFunction(1.0-capCalc[i]) }
        //else G.WriteMoveScratch(scratch18){i0,i1->DFunction(tot[i0],tot[i1])}
        G.ForPops {
            val dScale = it.Var(iDScalar)
            if (dScale > 0) {
                if (G.tick % 5 == 0) for (i in it) it.AddMoveN(i, 18, scratch18, dScale)
                else for (i in it) it.AddMoveN(i, 6, scratch6, dScale)
            }

        }
    }
}
