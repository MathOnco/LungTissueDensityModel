package _Raf._Thesis.DiffMods

import HAL.Util
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P
import PDE
import _Raf._Thesis.get

class MichaelisMentenConsumption(G:NSCLC,val resource:PDE,val halfMaxConc:Double,maxRates:P):NSCLCMod(G){
    val irate=G.AddParam(maxRates)
    init{
        resource.AddStepFn {
            G.ForPops{
                val maxRate=it.Var(irate)
                if(maxRate>-1){
                    for(i in it) resource.Add(i,-Util.MichaelisMenten(resource.Get(i),maxRate,halfMaxConc)*it[i])
                }
            }
        }
    }
}