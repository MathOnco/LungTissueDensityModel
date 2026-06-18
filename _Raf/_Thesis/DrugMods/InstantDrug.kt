package _Raf._Thesis.DrugMods

import PopGrid
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P
import java.lang.Double.max
import java.lang.Double.min

class InstantDrug(G: NSCLC, sensitivity:P, val Schedule:(Int)->Double, val DeathFn:((p:PopGrid, i:Int)->Double)):NSCLCMod(G){
    val isen=G.AddParam(sensitivity)
    override fun StepDivDie() {
        val dose=Schedule(G.tick)
        if(dose>0.0) {
            G.ForPops {
                val sen=it.Var(isen)
                if(sen>0.0){
                    for(i in it){
                        var dp=DeathFn(it,i)*dose*sen
                        if(dp>0)
                            it.AddDie(i,min(dp,1.0))
                    }
                }
            }
        }
    }
}