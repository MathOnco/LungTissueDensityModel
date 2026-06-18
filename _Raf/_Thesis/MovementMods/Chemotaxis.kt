package _Raf._Thesis.MovementMods

import _Raf._Thesis.GeneralMods.PDEGradientTracker
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.P

class Chemotaxis(G:NSCLC, val grads:PDEGradientTracker, val type:String, scalingFactor:P, maxVel:P):NSCLCMod(G){
//    val iScale=G.AddParam(scalingFactor)
//    val iMaxVel=G.AddParam(maxVel)
//    val scaledGrads=DoubleArray(3)
//    override fun StepMove() {
//        G.ForType(type){
//            val scale=it.Var(iScale)
//            if(scale!=0.0) {
//                val maxv=it.Var(iMaxVel)
//                val maxvSq=maxv*maxv
//                for(i in it) {
//                    scaledGrads[0]=grads.gradients[0][i]*scale
//                    scaledGrads[1]=grads.gradients[1][i]*scale
//                    scaledGrads[2]=grads.gradients[2][i]*scale
//                    var sum=0.0
//                    sum+=scaledGrads[0]*scaledGrads[0]
//                    sum+=scaledGrads[1]*scaledGrads[1]
//                    sum+=scaledGrads[2]*scaledGrads[2]
//                    if(sum>maxvSq) {
//                        val sumSqrt=sqrt(sum)
//                        scaledGrads[0]=scaledGrads[0]*maxv/sumSqrt
//                        scaledGrads[1]=scaledGrads[1]*maxv/sumSqrt
//                        scaledGrads[2]=scaledGrads[2]*maxv/sumSqrt
//                    }
//                    it.AddMoveGrad(i) {iFrom,iDir->
//                        scaledGrads[iDir]
//                    }
//                }
//            }
//        }
//    }
}