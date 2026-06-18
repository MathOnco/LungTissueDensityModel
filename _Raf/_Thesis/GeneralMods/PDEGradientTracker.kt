package _Raf._Thesis.GeneralMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*
import PDE

class PDEGradientTracker(G:NSCLC,val pde:PDE):NSCLCMod(G){
    var gradients=Array(3){Grid3Ddouble(G.xDim,G.yDim,G.zDim)}
    override fun StepPre() {
        DoubleGradPDE(pde,gradients){x,y,z->pde.Get(x,y,z)}
    }
}