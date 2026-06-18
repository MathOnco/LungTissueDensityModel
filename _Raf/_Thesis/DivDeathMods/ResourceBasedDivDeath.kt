package _Raf._Thesis.DivDeathMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P
import PDE
import java.lang.Double.max

class ResourceBasedDivDeath(G:NSCLC, val o2:PDE, startDie:P, mustDie:P, startDiv:P, maxDiv:P, maxDivRate:P):NSCLCMod(G){
    val iStartDie=G.AddParam(startDie)
    val iMustDie=G.AddParam(mustDie)
    val iStartDiv=G.AddParam(startDiv)
    val iMaxDiv=G.AddParam(maxDiv)
    val iMaxDivRate=G.AddParam(maxDivRate)
    override fun StepDivDie() {
        G.ForPops {
            val startDie=it.Var(iStartDie)
            val mustDie=it.Var(iMustDie)
            val startDiv=it.Var(iStartDiv)
            val maxDiv=it.Var(iMaxDiv)
            val maxDivRate=it.Var(iMaxDivRate)
            if(startDie>=0.0 && startDiv>=0.0) {
                for(i in it) {
                    val conc=max(o2.Get(i),0.0)
                    if(conc<startDie) {
                        if(conc<mustDie) it.AddDie(i,1.0)
                        else it.AddDie(i,-(conc-startDie)/(startDie-mustDie))
                    }
                    if(conc>startDiv) {
                        if(conc>maxDiv)
                            it.AddDivide(i,maxDivRate)
                        else {
                            it.AddDivide(i,maxDivRate*(conc-startDiv)/(maxDiv-startDiv))
                        }
                    } else
                        it.AddDivide(i,0.0)
                }
            }
        }
    }
}