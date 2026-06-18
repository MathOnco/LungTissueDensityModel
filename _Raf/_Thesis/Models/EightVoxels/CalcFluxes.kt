package _Raf._Thesis.Models.EightVoxels

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid

class CalcFluxes(G:NSCLC,val t:PopGrid):NSCLCMod(G){
    val scratch=IntArray(t.length)
    val fluxes=IntArray(t.length-1)
    override fun StepPre() {
        for(i in scratch.indices) scratch[i]=t.Get(i)
    }

    override fun StepDivDie() {
        for(i in scratch.indices) {
            if(i==0) scratch[i]=scratch[i]-t.Get(i)
            else if(i<t.length-1) scratch[i]=scratch[i]-t.Get(i)+scratch[i-1]
        }
        for(i in fluxes.indices) fluxes[i]+=scratch[i]
    }
}