package _Raf._Thesis.DivDeathMods

import HAL.Util.Bound
import _Raf._Thesis.GeneralMods.CapacityCalc
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P
import java.lang.Double.max
import java.lang.Math.pow

class LogisticGrowth(G:NSCLC, val growthRates:P, val capCalc:CapacityCalc):NSCLCMod(G) {
    val iGrowth=G.AddParam(growthRates)
    override fun Init(){
    }
    override fun StepDivDie() {
        capCalc.Update()
        G.ForPops {
            val gr=it.Var(iGrowth)
            if(gr>-1.0) {
                for(i in it) {
                    it.AddDivide(i,Bound(gr*(capCalc[i]),0.0,1.0))
                }
            }
        }
    }
}

