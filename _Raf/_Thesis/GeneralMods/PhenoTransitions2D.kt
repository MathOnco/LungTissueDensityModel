package _Raf._Thesis.GeneralMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod

class PhenoTransitions2D(G:NSCLC,val pheno1End:Int,val pheno2End:Int,val PhenoName:(px:Int,py:Int)->String,val TransitionProbs:(p1x:Int,p1y:Int,p2x:Int,p2y:Int)->Double):NSCLCMod(G) {
    val phenoNames=Array(pheno1End){x->Array(pheno2End){y->PhenoName(x,y)} }
    //transitions
    override fun StepTrans() {
        for(x in 0 until pheno1End) {
            for(y in 0 until pheno2End) {
                if(x<pheno1End-1) SetTransitions(x,y,x+1,y)
                if(x>0) SetTransitions(x,y,x-1,y)
                if(y<pheno2End-1) SetTransitions(x,y,x,y+1)
                if(y>0) SetTransitions(x,y,x,y-1)
            }
        }
    }

    fun SetTransitions(x1:Int,y1:Int,x2:Int,y2:Int){
        val prob=TransitionProbs(x1,y1,x2,y2)
        if(prob>0){
            val p1=G.GetPopGrid(phenoNames[x1][y1])
            val p2=G.GetPopGrid(phenoNames[x2][y2])
            for(i in p1){
                p1.AddTransition(i,p2,prob)
            }
        }
    }
}