package _Raf._Thesis.GeneralMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.IntGrad
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod

class PopGradientTracker(G:NSCLC,val type:String):NSCLCMod(G){
    var total=G.Total(type)
    var gradients=Array(6){Grid3Ddouble(G.xDim,G.yDim,G.zDim)}
    override fun StepPre() {
        IntGrad(total!!,gradients){x,y,z->total.Get(x,y,z)}
    }
}