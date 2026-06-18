package _Raf._Thesis.DiffMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P

class Diffusion(G:NSCLC,rates:P):NSCLCMod(G){
    val idiffRate=G.AddPDEParam(rates)
    override fun Init() {
        for(pde in G.pdes){
            pde.AddStepFn {
                val rate=pde.Var(idiffRate)
                pde.Diffusion(rate)
            }
        }
    }
}