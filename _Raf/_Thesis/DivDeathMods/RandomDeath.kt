package _Raf._Thesis.DivDeathMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P

class RandomDeath(G:NSCLC,val deathRates:P):NSCLCMod(G){
    val iDeath=G.AddParam(deathRates)
    override fun StepDivDie(){
        G.ForPops{
            val dr=it.Var(iDeath)
            if(dr>0.0) {
                for(i in it) {
                    it.AddDie(i,dr)
                }
            }
        }
    }
}