package _Raf._Thesis.DiffMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.indices
import PDE

class FieldBasedResourceProduction(G:NSCLC,val lung:Grid3Ddouble,val o2:PDE,val production:Double,val degredation:Double):NSCLCMod(G) {
    init {
        o2.AddStepFn {
            for(i in lung.indices) {
                o2.Add(i,lung.Get(i)*production)
                o2.Scale(i,degredation)
            }
        }
    }

}