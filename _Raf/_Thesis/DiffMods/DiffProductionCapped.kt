package _Raf._Thesis.DiffMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.indices
import PDE

class DiffProductionCapped(G:NSCLC,val diff:PDE, val power:Double,val Production:(Int)->Double):NSCLCMod(G){
    //options
    init{
        diff.AddStepFn {
            if(power==1.0) {
                for(i in G.indices) {
                    diff.Add(i,Production(i)*(1-diff.Get(i)))
                }
            } else {
                for(i in G.indices) {
                    val curr=diff.Get(i)
                    if(curr>1.0) diff.Add(i,-Production(i)*Math.pow(diff.Get(i)-1,power))
                    else diff.Add(i,Production(i)*Math.pow(1-diff.Get(i),power))
                }
            }
        }
    }
}