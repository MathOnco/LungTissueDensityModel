
package _Raf._Thesis

import HAL.GridsAndAgents.*
import HAL.Interfaces.Grid2D
import HAL.Interfaces.Grid3D
import HAL.Rand
import HAL.Tools.MultinomialCalc
import Mod
import java.lang.IllegalStateException
import java.lang.Math.pow

open class NSCLC(xDim:Int,yDim:Int,zDim:Int,seed:Long?=null,mmScaleFactor:Double=1.0):GenericPopModel(xDim, yDim, zDim,0.01){
    open val rng=seed?.let{Rand(it)}?:Rand()
    open val mn=MultinomialCalc(rng)
    open val MM_SCALE_FACTOR=mmScaleFactor
    open var MOVE_RATE=MOVE_RATE_BASE/(MM_SCALE_FACTOR*MM_SCALE_FACTOR)
    open val GLUC_CONSUMPTION=1.85e-10*PDE_FACTOR*DIFF_STEP/pow(MM_SCALE_FACTOR,3.0)//GLUCOSE
    open var GLUC_PRODUCTION=GLUC_PRODUCTION_BASE*PDE_FACTOR*DIFF_STEP/pow(MM_SCALE_FACTOR,3.0)
//    val GLUC_PRODUCTION=5.34e-7*PDE_FACTOR*DIFF_STEP/pow(MM_SCALE_FACTOR,3.0)
    //    var MOVE_RATE=1E-4/(MM_SCALE_FACTOR*MM_SCALE_FACTOR)
//    var DIFFUSION=0.002*DIFF_STEP/(MM_SCALE_FACTOR*MM_SCALE_FACTOR)// OXYGEN
open var DIFFUSION=0.0005*DIFF_STEP/(MM_SCALE_FACTOR*MM_SCALE_FACTOR)//GLUCOSE
    open val VOXEL_CAPACITY=1000000.0*pow(MM_SCALE_FACTOR,3.0)//1mm cubed=a million cells
    open val ENDO_CAPACITY=VOXEL_CAPACITY*ENDO_RATIO

    fun DensityToCells(density:Double):Int{
        return (density*(VOXEL_CAPACITY*(0.716102+0.0025))).toInt()
    }



    fun AddMod(newMod:NSCLCMod){
        assert(__stage<2)
        __stage=1
        mods.AddModule(newMod)
    }

    fun Step(){
        super.Step(this.mn)
    }
}


//grid unit=1/3 mm
//time unit=1 day
//MigraationRate=7.3e-9cm^2/s * 300gridUnit^2/cm^2 * (86400)s/day = 0.567648 units / day
//Proliferation(Tumor)=1cell/day
//Death(Tumor)=1e-5


/*
    cells divide proportional to o2 availability, cells die if not enough o2 exists. cells consume o2 via michaelis menten
 */

//class CellPressureMovementOld(G:NSCLC,val grads:Array<Grid3Ddouble>,val pressureSlope:Double,val randomMoveProb:Double,val pressureMax:Double,val popDenom:Double,val pressureMin:Double=0.0,val divBonus:Double=0.0):NSCLCMod//(G){
//    val totals=G.Total("any")
//    override fun StepMove() {
//        G.ForPops {
//            for(i in it) {
//                it.AddMove(i) {ifrom,j->
//                    val tot=totals[ifrom]
//                    var moveProb=Bound(randomMoveProb-((grads[j].Get(ifrom)*pressureSlope)/(tot+popDenom)),pressureMin,pressureMax)
//                    if(divBonus>0.0)  moveProb+=it.divideProbs[ifrom]*divBonus*moveProb
//                    moveProb
//                }
//            }
//        }
//    }
//}



//RandomCapacityLogistic(model,hashMapOf("cd8t" to 0.0,"any" to 0.1),hashMapOf("tumor" to 1.0,"normal" to 0.5)) {model.mn.Double(TUMOR_CAPACITY)}

//arterial O2: 10% (70mmHg), physoxia (stop dividing, homeostasis): 5.0% (38mmHg), start dying: 2.0% death max: 1.0%

/**
 * Immune
 * Neutrophils: N1 N2
 * Macrophages: M1 M2
 * TCells: CD8 (PD1+/-) CD4 Treg
 * NK Cells
 * APCs
 * B Cells
 *
 * Tumor
 * Warburg
 * PDL1+
 * Proliferative
 * Migratory
 * Quiescent
 * ProInflammatory?
 */


fun GetEndoCap(i:Int,lung:Grid3Ddouble,exp:Double,scale:Double,plus:Double):Double {
    return pow(lung.Get(i),exp)*scale+plus
}

//steady state diffusion, get proper rate


