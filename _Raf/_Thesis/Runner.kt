
package _Raf._Thesis

import FunctionCt
import HAL.GridsAndAgents.Grid3Ddouble
import HAL.Gui.OpenGL3DWindow
import HAL.Gui.TickTimer
import HAL.Interfaces.Grid3D
import HAL.Rand
import HAL.Tools.FileIO
import HAL.Util
import _Raf._Thesis.DiffMods.DiffProductionCapped
import _Raf._Thesis.DiffMods.Diffusion
import _Raf._Thesis.DiffMods.MichaelisMentenConsumption
import _Raf._Thesis.InitMods.InitCells
import HAL.Util.*
import PopGrid
import _Raf._Thesis.DivDeathMods.*
import _Raf._Thesis.GeneralMods.CapacityCalc
import _Raf._Thesis.DrugMods.InstantDrug
import _Raf._Thesis.GeneralMods.PhenoTransitions2D
import _Raf._Thesis.GeneralMods.ProbabilisticTransition
import _Raf._Thesis.InitMods.OnInitMod
import _Raf._Thesis.InitMods.InitCellClump
import _Raf._Thesis.InteractionMods.DensityDepKill
import _Raf._Thesis.Models.*
import _Raf._Thesis.Models.EightVoxels.CalcFluxes
import _Raf._Thesis.Models.EightVoxels.EightVoxelsDeath
import _Raf._Thesis.MovementMods.DensityFunctionMove
import _Raf._Thesis.MovementMods.DensityFunctionMoveHeterogenous
import _Raf._Thesis.MovementMods.DensityFunctionMoveHeterogenous2
import _Raf._Thesis.TissueMods.VegfO2CapShift
import _Raf._Thesis.VisAndDataMods.*
import java.lang.IllegalArgumentException
import java.lang.Math.pow
import kotlin.math.*


//val DIFF_STEP=5//seconds to timestep for oxygen
//val DIFF_STEP=20//seconds to timestep for glucose
val DIFF_STEP=300//seconds to timestep for glucose
//val MM_SCALE_FACTOR=1.0
//val MOVE_RATE=0.01/(MM_SCALE_FACTOR*MM_SCALE_FACTOR)
//val DIFFUSION=0.002*DIFF_STEP/(MM_SCALE_FACTOR*MM_SCALE_FACTOR)
//val VOXEL_CAPACITY=1000000.0*pow(MM_SCALE_FACTOR,3.0)//1mm cubed=a million cells
val DEATH_RATE=0.004
val ENDO_RATIO=1.0/33
//val O2_CONSUMPTION=4.5e-8*DIFF_STEP
val PDE_FACTOR=1.0
//val PDE_FACTOR=0.01//OXYGEN
//val O2_CONSUMPTION=4.5e-8*DIFF_STEP*PDE_FACTOR
//val O2_PRODUCTION=1.3e-6*DIFF_STEP*PDE_FACTOR


//val NORMAL_GROWTH_RATE=0.05
//val TUMOR_GROWTH_RATE=0.25
//val NORMAL_GROWTH_RATE=0.2
//val TUMOR_GROWTH_RATE=1.0
//val NORMAL_GROWTH_RATE=0.1
//val TUMOR_GROWTH_RATE=0.25
//val NORMAL_GROWTH_RATE=0.05
val ENDO_GROWTH_RATE=0.1
val EPI_GROWTH_RATE=0.1
val TUMOR_GROWTH_RATE=0.25
//val PROLIF_EXP=2.0
val PROLIF_EXP=1.0
//val TUMOR_DEATH_RATE=0.0125
val EPI_DEATH_RATE=0.00625
val TUMOR_DEATH_RATE=0.00625
//val PROLIF_EXP=2.0
//val PROLIF_MIG_EXP=2.0
val MIG_EXP=2.0
val MOVE_RATE_BASE=1E-6
//val GLUC_PRODUCTION_BASE=4e-9//for 0.05 GR and 2 EXP
//val GLUC_PRODUCTION_BASE=3e-9//for 0.05 GR and 3 EXP
//val GLUC_PRODUCTION_BASE=2.4e-9//for 0.05 GR and 4 EXP
//val GLUC_PRODUCTION_BASE=3.1e-9//for 0.1 GR and 4 EXP
val GLUC_PRODUCTION_BASE=4.5e-9//for 0.1 GR and 2 EXP
//val GLUC_PRODUCTION_BASE=3.6e-9//for 0.1 GR and 3 EXP
val PDE_ERROR_TOL=1E-4
fun P(vararg args:Pair<String,Double>)= hashMapOf(*args)

fun CustHeatMap(v:Double,min:Double=0.0,max:Double=1.0):Int{
    if(v==0.0)return BLACK
    else return Util.HeatMapParula(v,min,max)
}


fun NSCLC.WriteModelView(out:FileIO,Color:(Int)->Int){
    val sb=StringBuilder()
    out.Write("${this.xDim},${this.yDim},${this.zDim},")
    var ct=0
    for(i in 0 until length){
        val c=Color(i)
        if(c!=0) {
            sb.append("$i,$c,")
            ct++;
        }
    }
    out.Write("$ct,${sb.toString()}")
}

/*
TODO:
    add way to overwrite params


    cancer crusade:
    update text
    run additional models
 */

fun GetCenter(field:Grid3D):Int {
    return field.I(field.Xdim()/2,field.Ydim()/2,field.Zdim()/2)
}

open class MinimalModel(val lung:Grid3Ddouble,mmScaleFactor:Double=1.0):NSCLC(lung.xDim, lung.yDim, lung.zDim,mmScaleFactor=mmScaleFactor) {
    open val center=I(xDim/2,yDim/2,zDim/2)

    //    val hood = VonNeumannHood3D(false)
    //val hood=SemiMooreHood3D(false)
    open val hoodLen=18
    open val endoCaps=GenGrid3Ddouble(lung.xDim,lung.yDim,lung.zDim) {i-> lung.Get(i)*ENDO_CAPACITY}
    open val epi=this.GenPopGrid(listOf("epi","normal","tissue","live","any"),hoodLen)
    open val endo=this.GenPopGrid(listOf("endo","normal","live","any"),hoodLen)
    open val o2=this.GenPDEGrid(listOf("o2","body","any"),100,PDE_ERROR_TOL,0.51)
    open var capCalc:CapacityCalc?=null
    open var deathRates:RandomDeath?=null
    open var o2Growth:ResourceBasedDivDeath?=null
    open var endoGrowth:ConditionalCapacityLogistic?=null
    //var movement:DensityMovement?=null
//     var movement:DensityFunctionMove?=null
    open var movement:DensityFunctionMoveHeterogenous2?=null
    open var vegf:VegfO2CapShift?=null
    open var capGrowth:LogisticGrowth?=null
    open var o2Consumption:MichaelisMentenConsumption?=null
    open var diffusion:Diffusion?=null


    open fun InstantEndo(){
        vegf!!.StepPost()
        for(i in indices){
            val delta=endoCaps[i]-endo[i]
            endo.Divide(i,min(VOXEL_CAPACITY-Total("any")[i],delta).toInt())
        }
        UpdateStart()
    }

    open fun AddBaseMods(maxDivRate:P,deathRate:P,startDieO2:P,startDivO2:P,moveRates:P,capWeights:P,cap:Double,vegfRates:P,o2Consumptions:P) {
        endoCaps.Iter {endoCaps.Set(it,lung.Get(it)*ENDO_CAPACITY)}
        InitCells(this,epi) {i,x,y,z->DensityToCells(lung.Get(i))}
        InitCells(this,endo) {i,x,y,z->endoCaps.Get(i).toInt()}//GetLocalSteadyStatePop(DEATH_RATE,ENDO_GROWTH_RATE,endoCaps.Get(i)).toInt()}
        capCalc=CapacityCalc(this,cap,PROLIF_EXP)

        //proliferation and death
        deathRates=RandomDeath(this,deathRates=deathRate)
        o2Growth=ResourceBasedDivDeath(this,o2,
                startDie=startDieO2,
                mustDie=P("any" to 0.0),
                startDiv=startDivO2,
                maxDiv=P("any" to 0.6),
                maxDivRate=maxDivRate)
        endoGrowth=ConditionalCapacityLogistic(this,
                growthRates=P("endo" to ENDO_GROWTH_RATE,"any" to -1.0),
                capacityProps=P("any" to 1.0),totalType="endo",refreshDaily=true) {this.endoCaps.Get(it)}
        //movement
        //SlopeDensityMovement(this,moveRates){p1,p2->DFunction((p1+p2)/2)*SlopeMod(p1,p2)}
        //SlopeDensityMovement(this,moveRates){p1,p2->(1.0/(p2+frac))*Sigmoid((p1-p2).toDouble(),sigmoid)}

        //movement=DensityMovement(this,moveRates,capCalc!!) { it }
        movement=DensityFunctionMoveHeterogenous2(this,moveRates,1.0/6){pow(1.0-it,MIG_EXP)}
        //movement=DensityFunctionMove(this,moveRates){it}
        //Diffusion(this,rates=P("any" to 1.82e-3*DIFF_STEP))
        diffusion=Diffusion(this,rates=P("any" to DIFFUSION))
        //Diffusion(this,rates=P("any" to .10))
        //activity
        //DiffProductionCapped(this,o2,power=1.0) {this.endo.Get(it)*(1.5e-6)*(DIFF_STEP)}
        DiffProductionCapped(this,o2,power=1.0) {this.endo.Get(it)*GLUC_PRODUCTION}
        o2Consumption=MichaelisMentenConsumption(this,o2,0.5,maxRates=o2Consumptions)
        //vegf=VegfO2CapShift(this,endoCaps, STROMA_CAPACITY/2.0, ENDO_CAPACITY,o2,"sensitive",vegfRate)
        vegf=VegfO2CapShift(this,endoCaps,ENDO_CAPACITY*4,o2,vegfRates)
        //capGrowth=LogisticGrowth(this,maxDivRate,P("any" to STROMA_CAPACITY))
        capGrowth=LogisticGrowth(this,maxDivRate,capCalc!!)
    }

    open fun AddBaseParams(){
        AddBaseMods(maxDivRate = P("epi" to EPI_GROWTH_RATE,"endo" to ENDO_GROWTH_RATE,"tumor" to TUMOR_GROWTH_RATE,"any" to -1.0),
                deathRate = P("tumor" to TUMOR_DEATH_RATE,"epi" to EPI_DEATH_RATE,"endo" to 0.000435),
//                deathRate = P("tumor" to TUMOR_DEATH_RATE,"epi" to 1.0,"endo" to 0.000435),
//                deathRate = P("tumor" to 0.01875,"epi" to 0.00625,"endo" to 0.000435),
//                deathRate = P("tumor" to 0.025,"epi" to 0.00625,"endo" to 0.000435),
                startDieO2 = P("any" to 0.0),
                startDivO2 = P("tumor" to 0.3,"epi" to 0.5,"any" to -1.0),
                moveRates = P("any" to MOVE_RATE),
                //moveRates = P("any" to 1E-5),
                capWeights = P("any" to 1.0),
                cap = VOXEL_CAPACITY,
                vegfRates = P("tumor" to 1.0*ENDO_RATIO,"any" to 0.0),
                o2Consumptions = P("endo" to -1.0,"any" to GLUC_CONSUMPTION)
        )
    }
}

open class BaseModel(lung:Grid3Ddouble,mmScaleFactor:Double=1.0):MinimalModel(lung,mmScaleFactor) {
    val tumor = this.GenPopGrid(listOf("sensitive","tumor","tissue", "abnormal", "live", "any"),hoodLen)
}

open class TwoPhenos(lung:Grid3Ddouble):BaseModel(lung){
    val resistant=this.GenPopGrid(listOf("resistant","tumor", "abnormal", "live", "any"),hoodLen)
}

open class WarVegfPhenos(lung:Grid3Ddouble,val vegfPhenos:DoubleArray,val consumptionPhenos:DoubleArray,val minDivPhenos:DoubleArray,val maxDivPhenos:DoubleArray,val TransitionProbs:(x1:Int,y1:Int,x2:Int,y2:Int)->Double):MinimalModel(lung){
    val vegfPairs=Array(vegfPhenos.size){Pair("vegf$it",vegfPhenos[it]*ENDO_RATIO)}
    val consumptionPairs=Array(vegfPhenos.size){Pair("cons$it",consumptionPhenos[it]*GLUC_CONSUMPTION)}
    val minDivPairs=Array(vegfPhenos.size){Pair("cons$it",minDivPhenos[it])}
    val maxDivPairs=Array(vegfPhenos.size){Pair("cons$it",maxDivPhenos[it])}
    val evoPhenos=Array(vegfPhenos.size){v->Array(consumptionPhenos.size){c-> GenPopGrid(listOf("pheno$v-$c","vegf$v","cons$c","tumor","tissue","abnormal","live","any"),hoodLen)}}

    override fun Setup(pdeSteps:Int){
        super.Setup(pdeSteps)
        ChangeParams(o2Growth!!.iStartDiv,P(*minDivPairs))
        ChangeParams(o2Growth!!.iMaxDiv,P(*maxDivPairs))
        ChangeParams(o2Consumption!!.irate,P(*consumptionPairs))
        ChangeParams(vegf!!.iProd,P(*vegfPairs))
    }

    inline fun IterPhenos(Action:(v:Int,c:Int,p:PopGrid)->Unit){
        for(v in 0 until evoPhenos.size){
            for(c in 0 until evoPhenos[v].size){
                Action(v,c,evoPhenos[v][c])
            }
        }
    }

    override fun AddBaseParams(){
//        super.AddBaseParams()
        val vegfPairs=Array(vegfPhenos.size){Pair("vegf$it",vegfPhenos[it]*ENDO_RATIO)}
        val consumptionPairs=Array(vegfPhenos.size){Pair("cons$it",consumptionPhenos[it]*GLUC_CONSUMPTION)}
        val minDivPairs=Array(vegfPhenos.size){Pair("cons$it",minDivPhenos[it])}
        PhenoTransitions2D(this,vegfPairs.size,consumptionPairs.size,{px,py->"pheno$px-$py"},TransitionProbs)
        AddBaseMods(maxDivRate = P("epi" to EPI_GROWTH_RATE,"endo" to ENDO_GROWTH_RATE,"tumor" to 1.0,"any" to -1.0),
                deathRate = P("tumor" to 0.02,"epi" to 0.01,"endo" to 0.001),
                startDieO2 = P("any" to 0.0),
                startDivO2 = P("endo" to -1.0,"any" to 0.5,*minDivPairs),
                moveRates = P("any" to MOVE_RATE),
                //moveRates = P("any" to 1E-5),
                capWeights = P("any" to 1.0),
                cap = VOXEL_CAPACITY,
                vegfRates = P("tumor" to 0.1*ENDO_RATIO,"any" to 0.0),
                o2Consumptions = P(*consumptionPairs,"endo" to -1.0,"any" to GLUC_CONSUMPTION))
    }

    fun GetMaxWarColor(i:Int)=GetMaxPhenoColor(GetMaxPheno(i,consumptionPhenos.indices,"cons"))
    fun GetMaxVegfColor(i:Int)=GetMaxPhenoColor(GetMaxPheno(i,vegfPhenos.indices,"vegf"))
    fun GetMaxPhenoColor(pheno:Int)=if(pheno==-1) BLACK else CategorialColor(pheno)

    fun GetMaxPheno(i:Int,inds:IntRange,name:String):Int{
        var id=-1
        var max=0
        for(c in inds){
            val tot=Total("$name$c",i)
            if(tot>max){
            id=c
            max=tot
        }
        }
        return id
    }

    fun AvgWarCond(Cond:(Int)->Boolean):Double {
        var sum=0L
        var ct=0L
        for(i in indices){
            if(Cond(i)){
                for(j in consumptionPhenos.indices){
                    val pop=this.Total("cons$j",i)
                    sum+=pop*j
                    ct+=pop
                }
            }
        }
        return sum.toDouble()/ct
    }

    fun AvgVegfCond(Cond:(Int)->Boolean):Double {
        var sum=0L
        var ct=0L
        for(i in indices){
            if(Cond(i)){
                for(j in vegfPhenos.indices){
                    val pop=this.Total("vegf$j",i)
                    sum+=pop*j
                    ct+=pop
                }
            }
        }
        return sum.toDouble()/ct
    }

    fun AvgWarColor(i:Int):Int{
        val war=AvgWar(i)
        if(war==-1.0) return BLACK
        else return HeatMapParula(war,0.0,consumptionPhenos.size*1.0)
    }
    fun AvgVegfColor(i:Int):Int{
        val veg=AvgVegf(i)
        if(veg==-1.0) return BLACK
        else return HeatMapParula(veg,0.0,consumptionPhenos.size*1.0)
    }

    fun AvgWar(i:Int):Double{
        val tumor=this.Total("tumor",i)
        if(tumor==0) return -1.0
        var phenoSum=0.0
        for(j in consumptionPhenos.indices){
            phenoSum+=this.Total("cons$j",i)*j
        }
        return phenoSum/tumor
    }
    fun AvgVegf(i:Int):Double {
        val tumor=this.Total("tumor",i)
        if(tumor==0) return -1.0
        var phenoSum=0.0
        for(j in vegfPhenos.indices) {
            phenoSum+=this.Total("vegf$j",i)*j
        }
        return phenoSum/tumor
    }

    fun AvgWarTotal():Double {
        var phenoSum=0.0
        for(i in consumptionPhenos.indices){
            phenoSum+=this.TotalPop("cons$i")*i
        }
        return phenoSum/this.TotalPop("tumor")
    }

    fun AvgVegfTotal():Double{
        var phenoSum=0.0
        for(i in vegfPhenos.indices){
            phenoSum+=this.TotalPop("vegf$i")*i
        }
        return phenoSum/this.TotalPop("tumor")
    }


}

class NecroModel(lung:Grid3Ddouble):BaseModel(lung){
    val necro=this.GenPopGrid(listOf("necro","abnormal","any"),hoodLen)
    fun AddNecrosis(maxNecroRate:Double,necroO2:Double){
                ProbabilisticTransition(this,"epi",necro) { i->
            val o=max(o2.Get(i),0.0)
            if(o<necroO2) maxNecroRate*((necroO2-o)/necroO2) else 0.0
        }

    }
}

class WarburgModel(val o2Consumption2:Double,val minDivO22:Double,val mutProb:Double,val density:Double,val recordFreq:Int,val gifName:String?,val show:Boolean):BaseModel(if(density<0.0) LoadLungDefault(30) else GenGrid3Ddouble(30,30,30) {i-> density}){
    val warburg=this.GenPopGrid(listOf("warburg","tumor","tissue","abnormal","live","any"),hoodLen)
    val vis:Vis2D?
    val rec:LineRecorderMod
    val PET=FunctionCt(this,"tissue"){p,i->
        val r= p.Var(this.o2Consumption!!.irate)
        //if(r>0) MichaelisMenten(this.o2.Get(i),r,this.o2Consumption!!.halfMaxConc)*p[i] else 0.0}
        if(r>0) this.endo[i]*r*p[i]*1.0*(1.0-o2[i]) else 0.0}
    init {
        if(mutProb>0) {
            ProbabilisticTransition(this,"sensitive",warburg) {mutProb}
            ProbabilisticTransition(this,"warburg",tumor) {mutProb}
        }
        this.AddBaseParams()
        vis=if(show||gifName!=null) DefaultVis(this,show,gifName,recordFreq,3) else null

        //vis3D
        //if(show) Vis3D(this,1000,1000,{i,x,y,z->
        //    val tot=this.Total("any",i).toDouble()
        //    if(tot<STROMA_CAPACITY*2.0/3)
        //    else pow(this.Total("any",i)*1.0,1.0/3)/pow(STROMA_CAPACITY*4,1.0/3)
        //})
        //{i,x,y,z->
        //    val tot=this.Total("any",i).toDouble()
        //    if(this.tumor[i]>ENDO_CAPACITY/2.0) RGBA(this.tumor[i]/tot,0.0,this.epi[i]/tot,1.0)
        //    else RGBA(this.tumor[i]/tot,0.0,this.epi[i]/tot,0.1)
        //}
        if(show) Vis3D(this,1000,1000,{i,x,y,z->
            if(this.tumor[i]>0.0) 0.5
            else 0.0
        })
        {i,x,y,z->
            RGBA(1.0,1.0,1.0,1.0)
        }
        vis?.AddDraw("Warburg",{1.0},{VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)},{i,min,max-> if(warburg.Get(i)==0) Util.BLACK else Util.HeatMapParula(warburg.Get(i).toDouble(),0.0,VOXEL_CAPACITY)})
        vis?.AddDraw("PET",{PET.cts.GetMin()},{PET.cts.GetMax()},{v,min,max-> Util.HeatMapParula(v,min,max)},{i,min,max-> Util.HeatMapParula(PET[i],min,max)}) {g,z->
            if(z==zDim/2) {
                var maxPet=0.0
                var maxPeti=-1
                for(i in indices) {
                    if(tumor.Get(i)>0||warburg.Get(i)>0) {
                        if(PET[i]>maxPet) {
                            maxPet=PET[i]
                            maxPeti=i
                        }
                    }
                }
                val dist=Dist(xDim/2.0,yDim/2.0,zDim/2.0,ItoX(maxPeti).toDouble(),ItoY(maxPeti).toDouble(),ItoZ(maxPeti).toDouble()).toInt()
                if(g.In(xDim/2+dist,yDim/2)) g.SetPix(xDim/2+dist,yDim/2,RED)
                if(g.In(xDim/2-dist,yDim/2)) g.SetPix(xDim/2-dist,yDim/2,RED)
                if(g.In(xDim/2,yDim/2+dist)) g.SetPix(xDim/2,yDim/2+dist,RED)
                if(g.In(xDim/2,yDim/2-dist)) g.SetPix(xDim/2,yDim/2-dist,RED)
            }
        }
        rec=LineRecorderMod(this)
        rec.AddRecording("tumorPop",{recordFreq>0&&it%recordFreq==0}) {this.tumor.Pop().toDouble()}
        rec.AddRecording("tumorVol",{recordFreq>0&&it%recordFreq==0}) {this.tumor.OccupiedArea().toDouble()}
        rec.AddRecording("warburgPop",{recordFreq>0&&it%recordFreq==0}) {this.warburg.Pop().toDouble()}
        rec.AddRecording("warburgVol",{recordFreq>0&&it%recordFreq==0}) {this.warburg.OccupiedArea().toDouble()}
        rec.AddRecording("warburgAvgDist",{recordFreq>0&&it%recordFreq==0}) {warburg.fold(0.0) {acc,i-> acc+warburg[i]*this.Dist(I(xDim/2,yDim/2,zDim/2),i)}/warburg.Pop()}
        rec.AddRecording("tumorAvgDist",{recordFreq>0&&it%recordFreq==0}) {tumor.fold(0.0) {acc,i-> acc+warburg[i]*this.Dist(I(xDim/2,yDim/2,zDim/2),i)}/warburg.Pop()}
        rec.AddRecording("onEdge",{recordFreq>0&&it%recordFreq==0}) {var ct=0; ForEdge {i,x,y,z-> if(tumor[i]>0||warburg[i]>0) ct++}; ct.toDouble()}
        rec.AddRecording("totalTumorPop",{recordFreq>0&&it%recordFreq==0}) {TotalPop("tumor").toDouble()}
        rec.AddRecording("totalTumorVol",{recordFreq>0&&it%recordFreq==0}) {var ct=0;for(i in 0 until length) if(Total("tumor",i)>0) ct++;ct.toDouble()}
        rec.AddRecording("NPAC",{recordFreq>0&&it%recordFreq==0}) {NPAC()}
    }

//    fun Setup(){
//        super.Setup(10)
//        this.ChangeParams(this.o2Consumption!!.irate,P("endo" to -1.0,"warburg" to 4.5e-8*DIFF_STEP*o2Consumption2,"tumor" to 4.5e-8*DIFF_STEP*o2Consumption1,"any" to 4.5e-8*DIFF_STEP))
//        this.ChangeParams(this.o2Growth!!.iStartDiv,P("warburg" to minDivO22, "sensitive" to 0.3,"endo" to -1.0,"necro" to -1.0,"any" to 0.5))
//        this.ChangeParams(this.o2Growth!!.iMaxDivRate,P("endo" to 0.02,"warburg" to divRate2,"tumor" to divRate1,"any" to 1.0))
//        this.ChangeParams(this.movement!!.iDScalar,P("warburg" to 1E-5*migRate2,"tumor" to 1E-5*migRate1,"any" to 1E-5))
//        this.capGrowth!!.capCalc.totalExp=epiDensityExp
//        this.vegf!!.productionMax*=vegfRate
//    }

    fun CenteredClumps(initTumor:Int,initWarburg:Int){
        InitCellClump(this,0.0,this.tumor){dist,ct->initTumor}
        InitCellClump(this,0.0,warburg){dist,ct->initWarburg}
    }

    fun WarburgVol():Int {
        var vol=0
        for(i in this.indices) if(this.tumor[i]>0||this.warburg[i]>0) vol++
        return vol
    }


    fun NPAC():Double {
        //0) get tumor centroid
        var xCenter=0.0; var yCenter=0.0; var zCenter=0.0
        var ct=0
        XYZiter {x,y,z->
            if(tumor.Get(x,y,z)>0||warburg.Get(x,y,z)>0) {
                xCenter+=x;
                yCenter+=y;
                zCenter+=z;
                ct++
            }
        }
        xCenter/=ct;yCenter/=ct;zCenter/=ct
        //1) get PAC (mean metabolic radius of tumor)
        //1) get PAC (max radius of tumor)
        var maxRad=0.0
        val pacs=DoubleArray((sqrt((xDim*xDim+yDim*yDim+zDim*zDim).toDouble()).toInt()+1)*2)
        val pacCts=IntArray(pacs.size)
        var maxPet=0.0
        var maxPeti=-1
        for(i in indices) {
            if(tumor.Get(i)>0||warburg.Get(i)>0) {
                val dist=Dist(ItoX(i).toDouble(),ItoY(i).toDouble(),ItoZ(i).toDouble(),xCenter,yCenter,zCenter)
                maxRad=max(dist,maxRad)
                if(PET[i]>maxPet){
                    maxPet=PET[i]
                    maxPeti=i
                }
                //         pacs[dist.toInt()]+=PET[i]
                //         pacCts[dist.toInt()]++
            }
        }
//        println(Dist(ItoX(maxPeti).toDouble(),ItoY(maxPeti).toDouble(),ItoZ(maxPeti).toDouble(),xCenter,yCenter,zCenter)/maxRad)
        return Dist(ItoX(maxPeti).toDouble(),ItoY(maxPeti).toDouble(),ItoZ(maxPeti).toDouble(),xCenter,yCenter,zCenter)/maxRad
        //var pac=0.0
        //var pacSum=0.0
        //for(i in pacs.indices) {
        //    if(pacs[i]>0) {
        //        pacs[i]=pacs[i]/pacCts[i]
        //        pac+=pacs[i]*i
        //        pacSum+=pacs[i]
        //    }
        //}
        //println(((pac/pacSum)/maxRad).toString()+","+ArrToString(pacs,","))
        //return (pac/pacSum)/maxRad
        //2) get NPAC (ratio between tumor centroid distance to max PET and PAC)
    }

//    fun NPAC():Double {
//        //0) get tumor centroid
//        var xCenter=0.0;
//        var yCenter=0.0;
//        var zCenter=0.0;
//        var ct=0
//        XYZiter {x,y,z->
//            if(tumor.Get(x,y,z)>0||warburg.Get(x,y,z)>0) xCenter+=x; yCenter+=y; zCenter+=z; ct++
//        }
//        xCenter/=ct;yCenter/=ct;zCenter/=ct
//        //1) get PAC (mean metabolic radius of tumor)
//        //1) get PAC (max radius of tumor)
//        var maxRad=0.0
//        for(i in indices) {
//            if(tumor.Get(i)>0||warburg.Get(i)>0)
//                maxRad=max(Dist(ItoX(i).toDouble(),ItoY(i).toDouble(),ItoZ(i).toDouble(),xCenter,yCenter,zCenter),maxRad)
//        }
//        //2) get NPAC (ratio between tumor centroid distance to max PET and PAC)
//        var maxPet=0.0
//        var imax=0
//        for(i in PET.indices) if(PET[i]>maxPet && (tumor.Get(i)>0||warburg.Get(i)>0)) {
//            maxPet=PET[i]
//            imax=i
//        }
//        val maxDist=Dist(ItoX(imax).toDouble(),ItoY(imax).toDouble(),ItoZ(imax).toDouble(),xCenter,yCenter,zCenter)
//        return maxDist/maxRad
//    }

}

//    val totalGrads=PopGradientTracker(this,"any")

fun DefaultLungGen(density:Double,sideLen:Int=30)= if(density<0.0) LoadLungDefault(sideLen,18,34,32) else GenGrid3Ddouble(sideLen,sideLen,sideLen) {i-> density}

fun LineLung(vals:DoubleArray)= GenGrid3Ddouble(1,vals.size,1){i->vals[i]}

fun VisLayersGen(zDim:Int,nLayers:Int)= IntArray(nLayers){ round(((it+1.0)*zDim)/(nLayers+1)).toInt()  }

fun DefaultVisMin(model:BaseModel,show:Boolean,name:String?,recordFreq:Int,nlayers:Int=7):Vis2D{
    val sideLen=model.zDim
    val vis=Vis2D(model, VisLayersGen(sideLen,nlayers)  ,4,show,name,recordFreq)
    vis.AddDraw("CT",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
    vis.AddDraw("Tumor",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)})
    return vis
}

fun DefaultVis(model:BaseModel,show:Boolean,name:String?,recordFreq:Int,nlayers:Int=7,drawBars:Boolean=true,scaleFactor:Int=4): Vis2D {
    val sideLen=model.zDim
    val vis=Vis2D(model,VisLayersGen(sideLen,nlayers),scaleFactor,show,name,recordFreq,drawBars=drawBars)
    vis.AddDraw("Tumor",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)})
    vis.AddDraw("CT",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
    vis.AddDraw("gluc",{0.0},{1.0},{v,min,max->Util.HeatMapParula(v,min,max)}, {i,min,max-> Util.HeatMapParula(model.o2.Get(i),min,max)})
    vis.AddDraw("epi",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.epi.Get(i).toDouble(),min,max)})
    vis.AddDraw("endo",{1.0},{model.ENDO_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.endo.Get(i).toDouble(),min,max)})
    return vis
}

fun DefaultVisNoTumor(model:MinimalModel,show:Boolean,name:String?,recordFreq:Int,nlayers:Int=7,scaleFactor:Int=4,drawBars:Boolean=true): Vis2D {
    val sideLen=model.zDim
    val vis=Vis2D(model,VisLayersGen(sideLen,nlayers),scaleFactor,show,name,recordFreq,drawBars)
    vis.AddDraw("CT",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
    vis.AddDraw("O2",{0.0},{1.0},Util::HeatMapParula, {i,min,max-> Util.HeatMapParula(model.o2.Get(i),min,max)})
    vis.AddDraw("epi",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.epi.Get(i).toDouble(),min,max)})
    vis.AddDraw("endo",{1.0},{model.ENDO_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.endo.Get(i).toDouble(),min,max)})
    return vis
}

fun EvolutionVis(model:WarVegfPhenos,show:Boolean,name:String?,recordFreq:Int,nlayers:Int=3,drawBars:Boolean=true):Vis2D{
    val sideLen=model.zDim
//    val iCons=model.o2Consumption!!.irate
//    val iVegf=model.vegf!!.iProd
    val vis=Vis2D(model,VisLayersGen(sideLen,nlayers),4,show,name,recordFreq,drawBars)
//    val layers=TumorLayerFinder(model,"tumor")
    vis.AddDraw("CT",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
    vis.AddDraw("O2",{0.0},{1.0},Util::HeatMapParula, {i,min,max-> Util.HeatMapParula(model.o2.Get(i),min,max)})
    vis.AddDraw("epi",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.epi.Get(i).toDouble(),min,max)})
    vis.AddDraw("endo",{1.0},{model.ENDO_CAPACITY*2},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.endo.Get(i).toDouble(),min,max)})
    vis.AddDraw("Tumor",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapParula(v,min,max)}, {i,min,max-> CustHeatMap(model.Total("tumor",i).toDouble(),0.0,model.VOXEL_CAPACITY)})
//    vis.AddDraw("Layers",{0.0},{20.0},{v,min,max->Util.CategorialColor(v.toInt())},{i,min,max->Util.CategorialColor(layers[i])},{layers.Update()})
    vis.AddDraw("AvgCons",{0.0},{(model.consumptionPhenos.size-1)*1.0},{v,min,max->Util.HeatMapParula(v,min,max)},{i,min,max->model.AvgWarColor(i)})
    vis.AddDraw("AvgVegf",{0.0},{(model.vegfPhenos.size-1)*1.0},{v,min,max->Util.HeatMapParula(v,min,max)},{i,min,max->model.AvgVegfColor(i)})
    vis.AddDraw("C/V+C",{0.0},{1.0},{v,min,max->Util.HeatMapJet(v)},{i,min,max->if(model.Total("tumor",i)>0)Util.HeatMapJet(model.AvgWar(i)/(model.AvgVegf(i)+model.AvgWar(i)))else Util.BLACK})
//    vis.AddDraw("MaxWarburg",{0.0},{model.consumptionPhenos.size*1.0},{v, min, max -> Util.CategorialColor(v.toInt()) },{i, min, max -> model.GetMaxWarColor(i)})
//    vis.AddDraw("MaxVegf",{0.0},{model.vegfPhenos.size*1.0},{v, min, max -> Util.CategorialColor(v.toInt()) },{i, min, max -> model.GetMaxVegfColor(i)})
    //vis.AddDraw("Warburg",{0.0},{VOXEL_CAPACITY*4},{v,min,max -> Util.HeatMapParula(v,min,max) },{i,min,max -> var tot=0.0;model.ForPops{p->tot+=p.Var(iCons)*p[i]}; HeatMapParula(tot,min,max)})
    //vis.AddDraw("Vegf",{0.0},{VOXEL_CAPACITY*4},{v,min,max -> Util.HeatMapParula(v,min,max) },{i,min,max -> var tot=0.0;model.ForPops{p->tot+=p.Var(iVegf)*p[i]}; HeatMapParula(tot,min,max)})
    return vis
}

fun PhenoVis(model:WarVegfPhenos,show:Boolean,name:String?,recordFreq:Int,nlayers:Int=3,drawBars:Boolean):Vis2D{
    val sideLen=model.zDim
    val vis=Vis2D(model, IntArray(nlayers){ round(((it+1.0)*sideLen)/(nlayers+1)).toInt()  },4,show,name,recordFreq,drawBars)
    vis.AddDraw("CT",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
    vis.AddDraw("AvgCons",{0.0},{(model.consumptionPhenos.size-1)*1.0},{v,min,max->Util.HeatMapParula(v,min,max)},{i,min,max->model.AvgWarColor(i)})
    vis.AddDraw("AvgVegf",{0.0},{(model.vegfPhenos.size-1)*1.0},{v,min,max->Util.HeatMapParula(v,min,max)},{i,min,max->model.AvgVegfColor(i)})
    return vis
}


//fun LoadLungDefault(sideLen:Int,x:Int=-1,y:Int=-1,z:Int=-1)= LoadPartLungScaled("/Users/rafaelbravo/Desktop/Pythons/LIDC/lung3.csv",2.5,sideLen,sideLen,sideLen,3,Rand(),x,y,z)
fun LoadLungDefault(sideLen:Int,x:Int=-1,y:Int=-1,z:Int=-1)= LoadPartLungScaled("C:\\Users\\Rafael\\Desktop\\Pythons\\LIDC\\lung3.csv",2.5,sideLen,sideLen,sideLen,3,Rand(),x,y,z)

fun LoadLungDefault2():Grid3Ddouble {
    return LoadLung2("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\TestPatient.csv",30,30,30,65,0,100)
}

fun MoveDifferentialLung(xDim:Int,yDim:Int,zDim:Int,lowO2:Double,highO2:Double):Grid3Ddouble {
    val lung=Grid3Ddouble(xDim, yDim, zDim)
    lung.IXYZiter{i, x, y, z -> lung[i]=if(y>lung.yDim/2) lowO2 else highO2 }
    return lung
}

fun TestMoveFns(nSteps:Int,shortDim:Int,longDim:Int,minDensity:Double,maxDensity:Double,moveRate:Double,show:Boolean,DFunction:(Int)->Double):DataRecorder {
    val lung=MoveDifferentialLung(shortDim,longDim,shortDim,minDensity,maxDensity)
    val model=BaseModel(lung)
//    model.AddBaseMods(
//            maxDivRate = P("any" to 0.15),
//            deathRate = P("any" to DEATH_RATE),
//            startDieO2 = P("epi" to 0.0,"any" to -1.0),
//            startDivO2 = P("tumor" to 0.2,"any" to 0.5),
//            moveRates = P("any" to moveRate),
//            vegfRate = 2.0)
//            DFunction = DFunction){p1,p2->1.0}
    InitCells(model,model.tumor) {i,x,y,z->if(model.ItoX(i)==model.xDim/2&&model.ItoZ(i)==model.zDim/2&&(model.ItoY(i)==model.yDim/2+1||model.ItoY(i)==model.yDim/2))10 else 0}
    val rec=DataRecorder(model)
    rec.AddRecording("HighDensityMove") { model.tumor.fold(model.tumor.yDim){acc,i -> min(model.tumor.ItoY(i),acc) }.toDouble() }
    rec.AddRecording("LowDensityMove") { model.tumor.fold(0){acc,i -> max(model.tumor.ItoY(i),acc) }.toDouble() }
    rec.AddRecording("HighDensityVol") { model.tumor.fold(0){acc,i -> if(model.tumor.ItoY(i)<=model.tumor.yDim/2)acc+1 else acc }.toDouble()}
    rec.AddRecording("LowDensityVol") { model.tumor.fold(0){acc,i -> if(model.tumor.ItoY(i)>model.tumor.yDim/2)acc+1 else acc }.toDouble() }
    if(show) DefaultVis(model,true,"TestMoveFns",-1)
    model.Setup(10)

    var done=false
    for(i in 0 until nSteps) {
        model.Step()
        for(i in model.tumor) if(model.tumor.ItoY(i)==0||model.tumor.ItoY(i)==model.tumor.yDim-1) done=true
        if(done) break
    }
    rec.RecordStep()
    return rec
}


//fun GenMovementFn(moveType:String,constant:Double):(Int)->Double{
//   when(moveType){
//       "fraction"-> return {constant/(constant+it)}
//       "exponential"->return {1.0/pow(1.0+it,constant)}
//       "linear"->return{
//           val scale=(model.VOXEL_CAPACITY-it)/model.VOXEL_CAPACITY
//           if(scale<constant) constant
//           else scale
//       }
//       else->throw IllegalArgumentException("movetype must be fraction exponent or linear: $moveType")
//   }
//
//}

data class ModelOutput(val x:DoubleArray,val y:Double)
fun SlopeMod(slope:Double,min:Double,max:Double,p1:Int,p2:Int)= Bound((p1-p2)*slope+1,min,max)

fun EvalDrug(sched:DoubleArray,startDelay: Int,tick:Int)= if(tick-startDelay>0) sched[tick%sched.size] else 0.0

fun DispTissue(path:String,x:Int,y:Int,z:Int){
//    val lung=DefaultLungGen(1.0)
//    val lung=LoadLung2(path,40,40,10,x,y,z)
    val lung=LoadLung2(path,40,40,10,x,y,z)
//    LoadPartLung(path,1.0,30,30,30,null,0,65,100)
    val model=MinimalModel(lung,1.0)
    model.AddBaseParams()
    val vis=DefaultVisNoTumor(model,true,"LungTissue",1,nlayers = 1)
    model.Setup()
    while(true){
        model.Step()
        //println(model.epi.Pop().toDouble()/model.epi.length)
        //println(model.o2.GetAvg().toDouble())
        vis.ToPNG()
    }
}

class Runner {
    fun ModelTo3DCSV(model:NSCLC,path:String,RGBA:(i:Int)->Int) {
        val out=FileIO(path,"w")
        out.Write("${model.xDim},${model.yDim},${model.zDim},")
        model.IXYZiter {i,x,y,z->
            val color=RGBA(i)
            if(GetAlpha256(color)>0) {
                //out.Write("$color,$i")
                out.Write("${GetRed256(color)},${GetGreen256(color)},${GetBlue256(color)},${GetAlpha256(color)},$x,$y,$z,")
            }
        }
        out.Close()
    }

//    fun MoveDifferentialTest(moveType:String,constant:Double,moveRate:Double,show:Boolean)=TestMoveFns(10000,5,30,0.1,0.9,moveRate,show,GenMovementFn(moveType,constant))

//    fun DeathTests()

    fun MoveModel(sideLen:Int,nDays:Int,steadyStateO2:Double,tumorStartDivO2:Double,maxMove:Double,moveFrac:Double,show:Boolean,recordFreq:Int,hood:Int,name:String,x:Int=-1,y:Int=-1,z:Int=-1):DataRecorder {
        return MoveModelHelper(sideLen,nDays,steadyStateO2,tumorStartDivO2,maxMove,moveFrac,show,recordFreq,hood,name)
    }

    fun NecrosisModel(ideLen:Int,nDays:Int,show:Boolean,recordFreq:Int,name:String,x:Int=-1,y:Int=-1,z:Int=-1):DataRecorder {
        return NecrosisModelHelper(ideLen,nDays,show,recordFreq,name,x,y,z)
    }

    fun GetDoublingTimeTestHeaders(nDoubles:Int):Array<String> {
        return Array(nDoubles*3) {
            if(it<nDoubles) "Pop x2^${it+1}"
            else if(it<nDoubles*2) "Vol x2^${it%nDoubles+1}"
            else "Occupied x2^${it%nDoubles+1}"
        }
    }

    fun DoublingTimeTest(sideLen:Int,maxVolDoublingTimes:Int,nDoublingTimes:Int,nTicks:Int,density:Double,maxDivRate:Double,tumorDivO2:Double,initPop:Int,moveType:String,maxMove:Double,moveConst:Double,vis:Boolean,id:Int):DoubleArray {
        var iPopThresh=0
        var iVolThresh=0
        var iEdgeThresh=0
        val doubleTimes=DoubleArray(nDoublingTimes*3)
        val lung=GenGrid3Ddouble(sideLen,sideLen,sideLen) {i-> density}
        val G=BaseModel(lung)
//        G.AddBaseMods(
//                maxDivRate=P("any" to maxDivRate),
//                deathRate=P("any" to DEATH_RATE),
//                startDieO2=P("epi" to 0.0,"any" to -1.0),
//                startDivO2=P("epi" to 0.5,"tumor" to tumorDivO2,"any" to 0.0),
//                moveRates=P("any" to maxMove),
//                vegfRate=2.0)
//                DFunction = GenMovementFn(moveType,moveConst)){p1,p2->1.0}
        InitCellClump(G,0.0,G.tumor) {dist,ct-> initPop}
        if(vis) DefaultVis(G,false,"DoublingTimeTest$id",10)
        G.Setup(10)
        for(i in 0 until nTicks) {
            G.Step()
            var detectableCt=0
            for(i in G.tumor) {
                if(G.tumor[i]>density*1E6) detectableCt++
            }
            if(iPopThresh<nDoublingTimes&&G.tumor.Pop()>=initPop*pow(2.0,(iPopThresh+1).toDouble())) {
                doubleTimes[iPopThresh]=G.tick.toDouble()
                iPopThresh++
            }
            if(iVolThresh<nDoublingTimes&&detectableCt>=pow(2.0,(iVolThresh+1).toDouble())) {
                doubleTimes[iVolThresh+nDoublingTimes]=G.tick.toDouble()
                iVolThresh++
            }
            if(iEdgeThresh<nDoublingTimes&&G.tumor.OccupiedArea()>=pow(2.0,(iEdgeThresh+1).toDouble())) {
                doubleTimes[iEdgeThresh+nDoublingTimes*2]=G.tick.toDouble()
                iEdgeThresh++
            }
//            println(G.tumor.Pop())
            if(iVolThresh==maxVolDoublingTimes) break
        }
        return doubleTimes
    }

    fun MoveDifferential(sideLen:Int,nDays:Int,lowO2:Double,highO2:Double,tumorDivO2:Double,maxMove:Double,moveExp:Double,show:Boolean,recordFreq:Int,name:String):DataRecorder {
        val hoodLen=26
        val model=NSCLC(sideLen,sideLen,sideLen)
        val lung=Grid3Ddouble(sideLen,sideLen,sideLen)
        lung.IXYZiter {i,x,y,z-> lung[i]=if(y>lung.yDim/2) lowO2 else highO2}
        val endoCaps=Grid3Ddouble(lung.xDim,lung.yDim,lung.zDim)

        val tumor=model.GenPopGrid(listOf("tumor","epi","tissue","abnormal","live","any"),hoodLen)
        val epi=model.GenPopGrid(listOf("epi","normal","tissue","live","any"),hoodLen)
        val endo=model.GenPopGrid(listOf("endo","normal","live","any"),hoodLen)
        val o2=model.GenPDEGrid(listOf("o2","body","any"),100,0.0001,0.5)

        //initial condition
        endoCaps.Iter {endoCaps.Set(it,lung.Get(it)*model.ENDO_CAPACITY)}
        InitCells(model,epi) {i,x,y,z-> (lung.Get(i)*(model.VOXEL_CAPACITY-model.ENDO_CAPACITY)).toInt()}
        InitCells(model,endo) {i,x,y,z-> GetLocalSteadyStatePop(DEATH_RATE,0.1,endoCaps.Get(i)).toInt()}
        InitCells(model,tumor) {i,x,y,z-> if(model.ItoX(i)==model.xDim/2&&model.ItoZ(i)==model.zDim/2&&(model.ItoY(i)==model.xDim/2+1||model.ItoY(i)==model.xDim/2)) 100 else 0}
        //CenteredInitCells(model,0.0,tumor) {10}

        //Cell Rules
        RandomDeath(model,deathRates=P("any" to DEATH_RATE))
        ResourceBasedDivDeath(model,o2,startDie=P("epi" to 0.0,"any" to -1.0),mustDie=P("any" to 0.0),startDiv=P("tumor" to tumorDivO2,"any" to 0.5),maxDiv=P("any" to 0.51),maxDivRate=P("any" to 0.15))
        ConditionalCapacityLogistic(model,growthRates=P("endo" to 1.0,"any" to -1.0),capacityProps=P("any" to 1.0),totalType="endo",refreshDaily=true) {endoCaps.Get(it)}

        DensityFunctionMove(model,dScalar=P("any" to maxMove)) {1.0/pow(it+1.0,moveExp)}//pow(model.Total("any")[it].toDouble(),1.5))}

        //PDE
        DiffProductionCapped(model,o2,power=1.0) {endo.Get(it)*1.7e-6*(DIFF_STEP)}
        Diffusion(model,rates=P("any" to 1.82e-3*DIFF_STEP))
        MichaelisMentenConsumption(model,o2,0.5,maxRates=P("endo" to -1.0,"any" to 4.5e-8*DIFF_STEP))

        //draw
        var vis:Vis2D?=null
        if(show||recordFreq>0) {
            vis=Vis2D(model,intArrayOf(sideLen*1/8,sideLen*2/8,sideLen*3/8,sideLen*4/8,sideLen*5/8,sideLen*6/8,sideLen*7/8),5,show,name,recordFreq)
            vis.AddDraw("Tumor",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> HeatMapParula(v,min,max)},{i,min,max-> if(tumor.Get(i)==0) BLACK else HeatMapParula(tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)})
            vis.AddDraw("epi",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> HeatMapParula(v,min,max)},{i,min,max-> if(epi.Get(i)==0) BLACK else HeatMapParula(epi.Get(i).toDouble(),min,max)})
            vis.AddDraw("endo",{1.0},{model.ENDO_CAPACITY},{v,min,max-> HeatMapParula(v,min,max)},{i,min,max-> if(endo.Get(i)==0) BLACK else HeatMapParula(endo.Get(i).toDouble(),min,max)})
            vis.AddDraw("O2",{0.0},{1.0},::HeatMapParula,{i,min,max-> HeatMapParula(o2.Get(i),min,max)})
            vis.AddDraw("TumorWGrey",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> HeatMapParula(v,min,max)},{i,min,max->
                if(tumor.Get(i)==0) GreyScale(model.Total("any",i)*1.0/max)
                else HeatMapParula(tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)
            })
            vis.AddDraw("GreyScale",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> GreyScale(i,min,max)},{i,min,max-> GreyScale(model.Total("any",i)*1.0/max)})
        }

        //recording
        val rec=DataRecorder(model)
        rec.AddRecording("TumorPop") {tumor.Pop().toDouble()}
        rec.AddRecording("HighDensityMove") {tumor.fold(tumor.yDim) {acc,i-> min(tumor.ItoY(i),acc)}.toDouble()}
        rec.AddRecording("LowDensityMove") {tumor.fold(0) {acc,i-> max(tumor.ItoY(i),acc)}.toDouble()}
        rec.AddRecording("HighDensityVol") {tumor.fold(0) {acc,i-> if(tumor.ItoY(i)<=tumor.yDim/2) acc+1 else acc}.toDouble()}
        rec.AddRecording("LowDensityVol") {tumor.fold(0) {acc,i-> if(tumor.ItoY(i)>tumor.yDim/2) acc+1 else acc}.toDouble()}

        //main model
        model.Setup(10)
        var done=false
        for(i in 0 until nDays) {
            model.Step()
            for(i in tumor) {
                if(tumor.ItoY(i)==0||tumor.ItoY(i)==tumor.yDim-1) done=true
            }
            if(done) break
        }
        rec.RecordStep()
        vis?.ToPNG()
        model.End()
        return rec
    }

    fun EightVoxelsPop(nDays:Int,density:Double,maxMove:Double,moveExp:Double,recordFreq:Int):DataRecorder {
        val hoodLen=26
        val model=NSCLC(8,1,1)
        val lung=Grid3Ddouble(8,1,1)
        lung.Iter {lung[it]=density}
        val endoCaps=Grid3Ddouble(lung.xDim,lung.yDim,lung.zDim)

        val epi0=model.GenPopGrid(listOf("t0","epi","normal","tissue","live","any"),hoodLen)
        val epi1=model.GenPopGrid(listOf("t1","epi","normal","tissue","live","any"),hoodLen)
        val endo=model.GenPopGrid(listOf("endo","normal","live","any"),hoodLen)
        val o2=model.GenPDEGrid(listOf("o2","body","any"),100,0.000001,0.5)

        //initial condition
        endoCaps.Iter {endoCaps.Set(it,lung.Get(it)*model.ENDO_CAPACITY)}
        InitCells(model,epi0) {i,x,y,z-> if(i<4) (lung.Get(i)*(model.VOXEL_CAPACITY-model.ENDO_CAPACITY)).toInt() else 0}
        InitCells(model,epi1) {i,x,y,z-> if(i>=4) (lung.Get(i)*(model.VOXEL_CAPACITY-model.ENDO_CAPACITY)).toInt() else 0}
        InitCells(model,endo) {i,x,y,z-> GetLocalSteadyStatePop(DEATH_RATE,0.1,endoCaps.Get(i)).toInt()}

        //Cell Rules
        EightVoxelsDeath(model,epi0,epi1,DEATH_RATE,DEATH_RATE*0.01)
        ResourceBasedDivDeath(model,o2,startDie=P("epi" to 0.0,"any" to -1.0),mustDie=P("any" to 0.0),startDiv=P("any" to 0.5),maxDiv=P("any" to 0.8),maxDivRate=P("any" to 0.15))

        DensityFunctionMove(model,dScalar=P("any" to maxMove)) {1.0/pow(it+1.0,moveExp)}//pow(model.Total("any")[it].toDouble(),1.5))}

        //PDE
        DiffProductionCapped(model,o2,power=1.0) {endo.Get(it)*1.7e-6*(DIFF_STEP)}
        Diffusion(model,rates=P("any" to 1.82e-3*DIFF_STEP))
        MichaelisMentenConsumption(model,o2,0.5,maxRates=P("endo" to -1.0,"any" to 4.5e-8*DIFF_STEP))

        //recording
        val fluxes=arrayOf(CalcFluxes(model,epi0),CalcFluxes(model,epi1))
        val nTypes=2
        val nVoxels=8

        val rec=DataRecorder(model,recordFreq)

        for(t in 0 until nTypes) for(v in 0 until nVoxels-1) {
            rec.AddRecording("Flux_T${t}V${v}") {fluxes[t].fluxes[v].toDouble()}
        }
        for(t in 0 until nTypes) for(v in 0 until nVoxels) {
            rec.AddRecording("Pop_T${t}V${v}") {if(t==0) epi0.Get(v).toDouble() else epi1.Get(v).toDouble()}
        }

        //main model
        model.Setup(10)
        for(i in 0 until nDays) {
            model.Step()
        }
        model.End()
        return rec
    }


    fun EightVoxelsCow(sideLen:Int,nVoxels:Int,nSettlingSteps:Int,nSteps:Int,turnover:Double,pushScalar:Double,turnsPerDay:Int,brownian:Double,recordFreq:Int,tickPause:Int,initPops:DoubleArray):CowGrid {
        val win=if(tickPause>=0) OpenGL3DWindow(1000,1000,sideLen*nVoxels,sideLen,sideLen) else null
        val grid=CowGrid(sideLen,nVoxels,turnover,pushScalar,turnsPerDay,brownian,initPops)
        for(i in 0 until nSettlingSteps*turnsPerDay) {
            grid.Step(true)
            win?.let {grid.Draw(it,tickPause)}
        }
        for(i in 0 until nSteps*turnsPerDay) {
            grid.Step(false)
            grid.LookForCross(i)
            win?.let {grid.Draw(it,tickPause)}
            if((i+1)%recordFreq*turnsPerDay==0) grid.RecordState(i)
        }
        for(i in grid.CowCrossTimes.indices) if(grid.CowCrossTimes[i]==-1.0) grid.CowCrossTimes[i]=nSteps*turnsPerDay.toDouble()
        if(recordFreq<=0) grid.RecordState(nSteps*turnsPerDay)
        win?.Close()
        return grid
    }

    fun NecroTest(density:Double,deathRate:Double,startDieO2:Double,necroO2:Double,maxNecro:Double,endoKill:Double,days:Int,gifName:String?=null,recordFreq:Int=-1,show:Boolean=false):LineRecorderMod {
        val G=NecroModel(GenGrid3Ddouble(30,30,30) {i-> density})
//        G.AddBaseMods(maxDivRate=P("any" to 0.075),
//                deathRate=P("any" to DEATH_RATE,"tumor" to deathRate),
//                startDieO2=P("any" to startDieO2),
//                startDivO2=P("tumor" to 0.3,"endo" to -1.0,"necro" to -1.0,"any" to 0.5),
//                moveRates=P("any" to 5E-3),
//                vegfRate=2.0)
        // DFunction = GenMovementFn("fraction",1E5)){p1,p2->1.0}
        G.AddNecrosis(maxNecro,necroO2)
        var vis:Vis2D?=null
        if(show&&gifName==null) vis=DefaultVis(G,true,"NecroTest",-1)
        else if(gifName!=null) vis=DefaultVis(G,true,gifName,recordFreq)
        vis?.AddDraw("necro",{0.0},{G.VOXEL_CAPACITY},{v,min,max-> HeatMapParula(v,min,max)},{i,min,max-> if(G.necro.Get(i)==0) BLACK else HeatMapParula(G.necro.Get(i).toDouble(),min,max)})
        InitCellClump(G,0.0,G.tumor) {dist,ct-> 100}
        G.Setup(10)
        val rec=LineRecorderMod(G)
        if(endoKill>0.0) DensityDepKill(G,"abnormal","endo") {endoKill}
        rec.AddRecording("epiPop",{it%recordFreq==0}) {G.epi.Pop().toDouble()}
        rec.AddRecording("endoPop",{it%recordFreq==0}) {G.endo.Pop().toDouble()}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {G.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {G.tumor.OccupiedArea().toDouble()}
        rec.AddRecording("necroPop",{it%recordFreq==0}) {G.necro.Pop().toDouble()}
        rec.AddRecording("necroOcc",{it%recordFreq==0}) {G.necro.OccupiedArea().toDouble()}
        for(i in 0 until days) {
            G.Step()
        }
        G.End()
        return rec
    }

    fun BaseModelTest(density:Double,deathRate:Double=0.1,prolifRate:Double=1.0,moveFrac:Double=1E5,killEpi:Boolean=false,days:Int,recordFreq:Int,gifName:String?=null,show:Boolean=false):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30) else GenGrid3Ddouble(30,30,30) {i-> density}
        val G=BaseModel(lung)
        G.AddBaseParams()
//        val resistant=G.GenPopGrid(listOf("resistant","tumor","abnormal","live","any")) {G.hood}
//        G.AddBaseMods(maxDivRate=P("endo" to 0.01,"any" to 1.0),
//                deathRate=P("any" to DEATH_RATE,"tumor" to deathRate),
//                startDieO2=P("any" to 0.0),
//                startDivO2=P("tumor" to 0.3,"endo" to -1.0,"necro" to -1.0,"any" to 0.5),
//                moveRates=P("any" to 5E-4),
//                vegfRate=2.0)
        //DFunction = GenMovementFn("fraction",1E4)){p1,p2->SlopeMod(1E-5,0.0,3.0,p1,p2)}
        //        moveRates = P("any" to 5E-4)){min(it/ (STROMA_CAPACITY*0.5),0.01)}
        //val drug=InstantDrug(G, sensitivity = P("sensitive" to sensitiveDrugPower,"resistant" to resistantDrugPower,"any" to -1.0),Schedule = {EvalDrug(schedule,startDelay,G.tick)}){pop,i->(G.o2.Get(i))}
        var vis:Vis2D?=null
        if(show||gifName!=null) vis=DefaultVis(G,show,gifName,recordFreq,3)
//        if(show) Vis3D(G,1000,1000,{ x, y, z->pow(G.Total("tumor").Get(x,y,z)*1.0,1.0/3)/ pow(STROMA_CAPACITY*2,1.0/3)}){ x, y, z->RGB(x*1.0/G.xDim,y*1.0/G.yDim,z*1.0/G.zDim)}
//        InitCellClump(G,0.0,G.tumor) {dist,ct->1000}
        val rec=LineRecorderMod(G)
        rec.AddRecording("epiPop",{it%recordFreq==0}) {G.epi.Pop().toDouble()}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {G.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {G.tumor.OccupiedArea().toDouble()}
        InitCellClump(G,0.0,G.tumor) {dist,ct-> 1000}
        G.Setup(10)
        for(i in 0 until days) {
            G.Step()
        }
        G.End()
        return rec
    }

    fun PushTest(density1:Double,density2:Double,density1Rad:Double,cap:Double,days:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density1<0.0) LoadLungDefault(30,12,74,177) else GenGrid3Ddouble(30,30,30) {x,y,z-> if(Dist(x.toDouble(),y.toDouble(),z.toDouble(),15.0,15.0,15.0)<density1Rad) density1 else density2}
        val G=BaseModel(lung)
        G.AddBaseParams()
//        G.AddBaseMods(maxDivRate = P("endo" to 0.1,"any" to birthRateO2),
//                deathRate = P("tumor" to deathRateTumor,"any" to deathRateNormal),
//                startDieO2 = P("any" to 0.0),
//                startDivO2 = P("tumor" to 0.3,"endo" to -1.0,"necro" to -1.0,"any" to 0.5),
//                moveRates = P("any" to 1E-5),
//                vegfRate = 2.0)
        var vis:Vis2D?=null
        if(show||gifName!=null) vis=DefaultVis(G,show,gifName,recordFreq,3)
        InitCellClump(G,0.0,G.tumor) {dist,ct-> 1000}
        if(show) Vis3D(G,1000,1000,{i,x,y,z->
            val tot=G.Total("any",i).toDouble()
            if(tot<G.VOXEL_CAPACITY*2.0/3) 0.0
            else pow(G.Total("any",i)*1.0,1.0/3)/pow(G.VOXEL_CAPACITY*4,1.0/3)
        }) {i,x,y,z->
            val tot=G.Total("any",i).toDouble()
            if(G.tumor[i]>tot/2.0) RGBA(G.tumor[i]/tot,0.0,G.epi[i]/tot,1.0)
            else RGBA(G.tumor[i]/tot,0.0,G.epi[i]/tot,0.1)
        }
        val rec=LineRecorderMod(G)
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {G.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {G.tumor.OccupiedArea().toDouble()}
        G.Setup(10)
//        G.ChangeParams(G.capGrowth!!.iCapacity,P("any" to cap))
        for(i in 0 until days) {
            G.Step()
        }

        G.End()
        return rec

    }


    fun TumorDrugTest(density:Double,sensitiveDrugPower:Double,resistantDrugPower:Double,resistantDivRate:Double,sensitiveMutRate:Double,vegfRate:Double,days:Int,startDelay:Int,schedule:DoubleArray,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30,18,34,32) else GenGrid3Ddouble(30,30,30) {i-> density}
        val G=BaseModel(lung)
        val resistant=G.GenPopGrid(listOf("resistant","tumor","abnormal","live","any"),G.hoodLen)
        G.AddBaseParams()
        if(sensitiveMutRate>0.0) ProbabilisticTransition(G,"sensitive",resistant) {sensitiveMutRate}
        InstantDrug(G,sensitivity=P("sensitive" to sensitiveDrugPower,"resistant" to resistantDrugPower,"any" to -1.0),Schedule={EvalDrug(schedule,startDelay,G.tick)}) {pop,i-> (pop.DivideProb(i)*(G.o2[i]))}
        var vis:Vis2D?=null
        if(show||gifName!=null) vis=DefaultVis(G,show,gifName,recordFreq,3)
//        vis?.AddDraw("Resistant",BarColor={v,min,max-> HeatMapParula(v,min,max)},BarMin={0.0},BarMax={1.0}, {i,min,max-> if(resistant.Get(i)==0) BLACK else HeatMapParula(resistant.Get(i).toDouble(),0.0,STROMA_CAPACITY)})
//        vis?.AddDraw("Drug",BarColor={v,min,max-> HeatMapParula(v)},BarMin={0.0},BarMax={1.0}, {i,min,max-> HeatMapRGB(G.endo.Get(i).toDouble()*(EvalDrug(schedule,startDelay,G.tick))/ENDO_CAPACITY)})

        //vis3D
        if(show) Vis3D(G,1000,1000,{i,x,y,z->
            val tot=G.Total("any",i).toDouble()
            if(tot<G.VOXEL_CAPACITY*2.0/3) 0.0
            else pow(G.Total("any",i)*1.0,1.0/3)/pow(G.VOXEL_CAPACITY*4,1.0/3)
        }) {i,x,y,z->
            val tot=G.Total("any",i).toDouble()
            if(G.tumor[i]+resistant[i]>tot/2.0) RGBA(G.tumor[i]/tot,resistant[i]/tot,G.epi[i]/tot,1.0)
            else RGBA(G.tumor[i]/tot,resistant[i]/tot,G.epi[i]/tot,0.1)
        }

        InitCellClump(G,0.0,G.tumor) {dist,ct-> 1000}
        val rec=LineRecorderMod(G)
        rec.AddRecording("sensitivePop",{it%recordFreq==0}) {G.tumor.Pop().toDouble()}
        rec.AddRecording("resistantPop",{it%recordFreq==0}) {resistant.Pop().toDouble()}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {G.TotalPop("tumor").toDouble()}
        G.Setup(10)
        G.ChangeParams(G.vegf!!.iProd,P("tumor" to vegfRate))
        G.ChangeParams(G.o2Growth!!.iMaxDivRate,P("resistant" to resistantDivRate,"any" to 1.0))
        G.ChangeParams(G.capGrowth!!.iGrowth,P("resistant" to resistantDivRate,"any" to 1.0))
        for(i in 0 until days) {
            G.Step()
        }
        G.End()
        return rec
    }

    fun ParamSweep(vegfRate:Double,divRate:Double,migRate:Double,o2Consumption:Double,minDivO2:Double,density:Double,days:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30) else GenGrid3Ddouble(30,30,30) {i-> density}
        val G=BaseModel(lung)
        G.AddBaseParams()
        var vis:Vis2D?=null
        if(show||gifName!=null) DefaultVis(G,show,gifName,recordFreq,3)

        //vis3D
        if(show) Vis3D(G,1000,1000,{i,x,y,z->
            val tot=G.Total("any",i).toDouble()
            if(tot<G.VOXEL_CAPACITY*2.0/3) 0.0
            else pow(G.Total("any",i)*1.0,1.0/3)/pow(G.VOXEL_CAPACITY*4,1.0/3)
        }) {i,x,y,z->
            val tot=G.Total("any",i).toDouble()
            if(G.tumor[i]>G.ENDO_CAPACITY/2.0) RGBA(G.tumor[i]/tot,0.0,G.epi[i]/tot,1.0)
            else RGBA(G.tumor[i]/tot,0.0,G.epi[i]/tot,0.1)
        }

        InitCellClump(G,0.0,G.tumor) {dist,ct-> 1000}
        val rec=LineRecorderMod(G)
        rec.AddRecording("sensitivePop",{it%recordFreq==0}) {G.tumor.Pop().toDouble()}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {G.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {G.tumor.OccupiedArea().toDouble()}
        rec.AddRecording("tumorEndo",{it%recordFreq==0}) {G.endo.fold(0) {acc,i-> if(G.tumor[i]==0) acc else acc+G.endo[i]}.toDouble()}
        G.Setup(10)
        G.ChangeParams(G.o2Consumption!!.irate,P("endo" to -1.0,"tumor" to 4.5e-8*DIFF_STEP*o2Consumption,"any" to 4.5e-8*DIFF_STEP))
        G.ChangeParams(G.o2Growth!!.iStartDiv,P("tumor" to minDivO2,"endo" to -1.0,"necro" to -1.0,"any" to 0.5))
        G.ChangeParams(G.o2Growth!!.iMaxDivRate,P("endo" to 0.02,"tumor" to divRate,"any" to 1.0))
        G.ChangeParams(G.movement!!.iDScalar,P("tumor" to 1E-5*migRate,"any" to 1E-5))
        G.ChangeParams(G.vegf!!.iProd,P("tumor" to vegfRate*ENDO_RATIO,"any" to 0.0))
        for(i in 0 until days) {
            G.Step()
        }
        G.End()
        return rec
    }

    fun NewAngio(vegfRate:Double,endoMaxCap:Double,endoGrowth:Double,density:Double,days:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30) else GenGrid3Ddouble(30,30,30) {i-> density}
        val model=BaseModel(lung)
        model.AddBaseParams()
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,3) else null
        InitCellClump(model,0.0,model.tumor) {dist,ct-> 1000}
        val rec=LineRecorderMod(model)
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {model.tumor.OccupiedArea().toDouble()}
        rec.AddRecording("endoPop",{it%recordFreq==0}) {model.endo.Pop().toDouble()}
        rec.AddRecording("centerEndo",{it%recordFreq==0}) {model.endo.Get(15,15,15).toDouble()}
        rec.AddRecording("centerEpi",{it%recordFreq==0}) {model.epi.Get(15,15,15).toDouble()}
        rec.AddRecording("centerTumor",{it%recordFreq==0}) {model.tumor.Get(15,15,15).toDouble()}
        rec.AddRecording("centerO2",{it%recordFreq==0}) {model.o2.Get(15,15,15)}
//        vis?.AddDraw("vegf",{0.0},{model.vegf!!.maxCap},{v,min,max->HeatMapParula(v,min,max)},{i,min,max->CustHeatMap(model.Total(model.vegf!!.producer,i)*model.vegf!!.vegfProduction,min,max)})
        model.Setup()
        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to endoGrowth))
        model.ChangeParams(model.vegf!!.iProd,P("tumor" to vegfRate))
        model.ChangeParams(model.capGrowth!!.iGrowth,P("endo" to endoGrowth))
        model.vegf!!.maxCap=endoMaxCap*model.ENDO_CAPACITY
        for(i in 0 until days) model.Step()
        model.End()
        return rec

    }

    //NEED TO REFACTOR VEGF
    fun WarburgAngioTest(vegfRate:Double,endoGrowth:Double,o2Consumption:Double,minDivO2:Double,density:Double,initWarburg:Int,initAngio:Int,days:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30) else GenGrid3Ddouble(30,30,30) {i-> density}
        val model=WarburgModel(o2Consumption,minDivO2,0.0,density,recordFreq,gifName,show)
//        model.vegf!!.producer="sensitive"
//        model.vegf!!.vegfProduction=vegfRate*ENDO_RATIO
        model.CenteredClumps(initWarburg,initAngio)
        model.Setup()
        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to endoGrowth))
        for(i in 0 until days) model.Step()
        model.End()
        return model.rec
    }


    fun SingleSpeciesTest(vegfRate:Double,o2Consumption:Double,minDivO2:Double,density:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30,17,28,41) else GenGrid3Ddouble(30,30,30) {i-> density}
        return SingleSpeciesExpt(lung,vegfRate,o2Consumption,minDivO2,0.8,initPop,days,tumorSize,recordFreq,gifName,show) {m-> m.vegf!!.maxCap=m.ENDO_CAPACITY*5}
    }

    fun SingleSpeciesTestMinMaxDiv(vegfRate:Double,o2Consumption:Double,density:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDefault(30,17,28,41) else GenGrid3Ddouble(30,30,30) {i-> density}
        val logCons=log2(o2Consumption)
        return SingleSpeciesExpt(lung,vegfRate,o2Consumption,0.3-logCons,0.8-logCons,initPop,days,tumorSize,recordFreq,gifName,show) {m-> m.vegf!!.maxCap=m.ENDO_CAPACITY*5}
    }

    fun FromCenterInvasion(insideDensity:Double,outsideDensity:Double,insideRadius:Double,vegfRate:Double,endoGrowth:Double,o2Consumption:Double,minDivO2:Double,maxDivO2:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=GenGrid3Ddouble(30,30,30) {i-> outsideDensity}
        val hood=SphereHood(true,insideRadius)
        val ct=lung.MapHood(hood,15,15,15)
        for(i in 0 until ct) {
            lung[hood[i]]=insideDensity
        }
        return SingleSpeciesExpt(lung,vegfRate,o2Consumption,minDivO2,maxDivO2,initPop,days,tumorSize,recordFreq,gifName,show,{rec,recordFreq,model->
            rec.AddRecording("tumorEscaped",{it%recordFreq==0},{model.tumor.fold(0.0) {agg,i-> if(model.Dist(i,model.center)>insideRadius) agg+model.tumor[i] else agg}})
        })//{it.ChangePDEParams(it.diffusion!!.idiffRate,P("any" to diffRate*DIFF_STEP))}
    }

    fun MultiSpeciesModel(lung:Grid3Ddouble,evoSteps:Int,evoExp:Double,transProb:Double,minMaxDiv:Boolean=false):WarVegfPhenos {
        val warPhenos=DoubleArray(evoSteps) {pow(evoExp,it.toDouble())}
        val vegfPhenos=DoubleArray(evoSteps) {if(it==0) 0.0 else pow(evoExp,it-1.0)}
        //val divMins=DoubleArray(evoSteps){if(minMaxDiv)0.3-it*0.05 else 0.3}
        val divMins=DoubleArray(evoSteps) {0.3}
        val divMaxs=DoubleArray(evoSteps) {if(minMaxDiv) 0.8-it*0.1 else 0.8}
        //val divPhenos=DoubleArray(evoSteps){((warPhenos[it])/pow(evoExp,evoSteps-1.0))*(consMax-consMin)+consMin}
        val model=WarVegfPhenos(lung,vegfPhenos,warPhenos,divMins,divMaxs) {x1,y1,x2,y2-> transProb}
        return model
    }

    fun PhenoInitDensity(density:Double,transProb:Double,consInit:Int,vegfInit:Int,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,drawBars:Boolean,show:Boolean):LineRecorderMod {
        val lung=GenGrid3Ddouble(30,30,30) {i-> density}
        return PhenoInit(lung,15,15,15,transProb,consInit,vegfInit,initPop,days,tumorSize,recordFreq,gifName,drawBars,show)
    }

    fun PhenoInitLung(path:String,x:Int,y:Int,z:Int,xStart:Int,yStart:Int,zStart:Int,transProb:Double,consInit:Int,vegfInit:Int,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=LoadLung2(path,30,30,30,x,y,z)
        return PhenoInit(lung,xStart,yStart,zStart,transProb,consInit,vegfInit,initPop,days,tumorSize,recordFreq,gifName,true,show)
    }

    fun PhenoInit(lung:Grid3Ddouble,xStart:Int,yStart:Int,zStart:Int,transProb:Double,consInit:Int,vegfInit:Int,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,drawBars:Boolean,show:Boolean):LineRecorderMod {
        val model=MultiSpeciesModel(lung,5,2.0,transProb)
        model.AddBaseParams()
        InitCellClump(model,0.0,model.GetPopGrid("pheno$vegfInit-$consInit"),xStart,yStart,zStart) {dist,ct-> initPop}
//        InitCells(model,model.GetPopGrid("pheno$consInit-$vegfInit")){i,x,y,z->if(y==0) initPop else 0}
        val rec=LineRecorderMod(model)
        val vis=if(show||gifName!=null) PhenoVis(model,show,gifName,recordFreq,1,drawBars) else null
        var layers1:LayerFinder?=null
        var layers2:LayerFinder?=null
        var isDenseNormal:BooleanArray?=null
        if(show) {
            layers1=LayerFinder(model) {model.Total("tumor")[it]>0}
            layers2=LayerFinder(model) {model.epi[it]>model.VOXEL_CAPACITY/5}
            Save3D(model,1000,1000,gifName!!,{it%recordFreq==0},null) {i,x,y,z->
                if(model.AvgVegf(i)+model.AvgWar(i)>1.0) {
                    val pop=model.Total("tumor",i)
                    val vegf=model.AvgVegf(i)*2+0.01
                    val cons=model.AvgWar(i)*2+0.01
                    val density=pop/(model.VOXEL_CAPACITY*1.0)
                    //val color=HeatMapJet(cons/(cons+vegf),0.0,1.0)
                    RGBA(cons/3+0.2,0.2,vegf/3+0.2,1.0)
                } else if(layers1[i]==1) RGBA(1.0,1.0,1.0,0.1)
                else if(layers2[i]==1) RGBA(0.0,1.0,0.0,0.05)
                else RGBA(0.0,0.0,0.0,0.0)
            }
        }
        rec.AddRecording("consAvg",{it%recordFreq==0}) {model.AvgWarTotal()}
        rec.AddRecording("vegfAvg",{it%recordFreq==0}) {model.AvgVegfTotal()}
        rec.AddRecording("consAvgDenseNormal",{it%recordFreq==0}){model.AvgWarCond{isDenseNormal!![it]} }
        rec.AddRecording("vegfAvgDenseNormal",{it%recordFreq==0}){model.AvgVegfCond{isDenseNormal!![it]} }
        rec.AddRecording("consAvgSparseNormal",{it%recordFreq==0}){model.AvgWarCond{!isDenseNormal!![it]} }
        rec.AddRecording("vegfAvgSparseNormal",{it%recordFreq==0}){model.AvgVegfCond{!isDenseNormal!![it]} }
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.TotalPop("tumor").toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {
            var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }; agg.toDouble()
        }
        model.Setup()
        isDenseNormal=BooleanArray(model.length){model.epi[it]>model.VOXEL_CAPACITY/5}
        for(i in 0 until days) {
            model.Step()
            if(show) {
                layers1?.Update()
                layers2?.Update()
            }
            if(GetTumorVol(model)>tumorSize) break
        }
        val out=FileIO("PhenosSepTest.csv","w")
        model.WriteModelView(out) {
            if(model.Total("tumor",it)>0) {
                val veg=model.AvgVegf(it)+Util.DOUBLE_EPSILON
                val war=model.AvgWar(it)+Util.DOUBLE_EPSILON
                val prop=war/(war+veg)
                if(prop>=3.0/5) {
                    Util.HeatMapJet(prop)

                } else 0
            } else 0
        }
        model.WriteModelView(out) {
            if(model.Total("tumor",it)>0) {
                val veg=model.AvgVegf(it)+Util.DOUBLE_EPSILON
                val war=model.AvgWar(it)+Util.DOUBLE_EPSILON
                val prop=war/(war+veg)
                if(prop>=2.0/5&&prop<3.0/5) {
                    Util.HeatMapJet(prop)

                } else 0
            } else 0
        }
        model.WriteModelView(out) {
            if(model.Total("tumor",it)>0) {
                val veg=model.AvgVegf(it)+Util.DOUBLE_EPSILON
                val war=model.AvgWar(it)+Util.DOUBLE_EPSILON
                val prop=war/(war+veg)
                if(prop<2.0/5) {
                    Util.HeatMapJet(prop)

                } else 0
            } else 0
        }
        out.Close()
        model.End()
        return rec
    }

    fun DifferentDensityInvasion(d1:Double,d2:Double,densityLengths:Int,transProb:Double,initPop:Int,days:Int,stopPop:Int,recordFreq:Int,gifName:String?,show:Boolean):RegionRecorderMod {
        val lung=GenGrid3Ddouble(5,densityLengths*2,5) {x,y,z-> if(y<densityLengths) d1 else d2}
        val model=MultiSpeciesModel(lung,5,2.0,transProb)
        InitCells(model,model.GetPopGrid("pheno0-0")) {i,x,y,z-> if(y==0) initPop else 0}
        val regions=GenGrid3Dint(model.xDim,model.yDim,model.zDim) {x,y,z-> y}
        val rec=RegionRecorderMod(model,regions,Array(model.yDim) {"line$it"}) {}
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3) else null
//        rec.AddRegionRecording("consAvg",{it%recordFreq==0},{model.Total("tumor",it).toDouble()}){var tot=0.0;for(i in 0 until 5)tot+=(model.Total("cons$i",it)*i);tot}
//        rec.AddRegionRecording("vegfAvg",{it%recordFreq==0},{model.Total("tumor",it).toDouble()}){var tot=0.0;for(i in 0 until 5)tot+=(model.Total("vegf$i",it)*i);tot}
//        rec.AddRegionRecording("tumorAvg",{it%recordFreq==0},{1.0}){model.Total("tumor",it).toDouble()}
//        rec.AddRegionRecording("endoAvg",{it%recordFreq==0},{1.0}){model.Total("endo",it).toDouble()}
//        rec.AddRegionRecording("epiAvg",{it%recordFreq==0},{1.0}){model.Total("epi",it).toDouble()}
        model.Setup()
        for(i in 0 until days) {
            model.Step()
            var minPop=Integer.MAX_VALUE
            for(x in 0 until model.xDim) for(z in 0 until model.zDim) minPop=min(model.Total("tumor",model.I(x,model.yDim-1,z)),minPop)
            if(minPop>stopPop) break
        }
        rec.RegionRecord("consAvg",{model.Total("tumor",it).toDouble()}) {var tot=0.0;for(i in 0 until 5) tot+=(model.Total("cons$i",it)*i);tot}
        rec.RegionRecord("vegfAvg",{model.Total("tumor",it).toDouble()}) {var tot=0.0;for(i in 0 until 5) tot+=(model.Total("vegf$i",it)*i);tot}
        rec.RegionRecord("tumorAvg",{1.0}) {model.Total("tumor",it).toDouble()}
        rec.RegionRecord("endoAvg",{1.0}) {model.Total("endo",it).toDouble()}
        rec.RegionRecord("epiAvg",{1.0}) {model.Total("epi",it).toDouble()}
//        rec.RegionRecord("tumorAvg",{it%recordFreq==0},{1.0}){model.Total("tumor",it).toDouble()}
        rec.Record("EndDay",model.tick.toDouble())
        model.End()
        return rec
    }

    fun _InitDensityInvasionRow(density:Double,speciesNames:Array<String>,initPop:Int,transProb:Double,speciesProps:DoubleArray,densityLengths:Int,recordFreq:Int,gifName:String?,show:Boolean,roundIndex:Int,prevRec:LineRecorderMod?,days:Int,stopPop:Int):Pair<LineRecorderMod,DoubleArray> {
        val model=MultiSpeciesModel(GenGrid3Ddouble(5,densityLengths,5) {i-> density},5,2.0,transProb)
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3) else null
        val rec=LineRecorderMod(model)
        prevRec?.let {rec.CopyData(prevRec)}
        OnInitMod(model) {
            val mn=model.mn
            for(x in 0 until model.xDim) {
                for(z in 0 until model.zDim) {
                    mn.Setup(initPop)
                    for((i,name) in speciesNames.withIndex()) {
                        val pop=model.GetPopGrid(name)
                        pop.Divide(pop.I(x,0,z),mn.Sample(speciesProps[x*(25*5)+z*25+i]))
                    }
                }
            }
        }
        model.Setup()
        for(i in 0 until days) {
            model.Step()
            var minPop=Integer.MAX_VALUE
            for(x in 0 until model.xDim) for(z in 0 until model.zDim) minPop=min(model.Total("tumor",model.I(x,model.yDim-1,z)),minPop)
            if(minPop>stopPop) break
        }
        model.End()
        //get props at the edge and multiply * 1000
        var totalPop=0L
        for(x in 0 until model.xDim) for(z in 0 until model.zDim) totalPop+=model.Total("tumor",model.I(x,model.yDim-1,z))
        for((i,name) in speciesNames.withIndex()) {
            var currPop=0L
            for(x in 0 until model.xDim) for(z in 0 until model.zDim) currPop+=model.Total(name,model.I(x,model.yDim-1,z))
//        speciesProps[i]=currPop.toDouble()/totalPop
            rec.Record("${name}-round$roundIndex",currPop.toDouble()/totalPop)
        }
        for(x in 0 until model.xDim) {
            for(z in 0 until model.zDim) {
                val voxelPop=model.Total("tumor",model.I(x,model.yDim-1,z))
                for((i,name) in speciesNames.withIndex()) {
                    speciesProps[x*(25*5)+z*25+i]=model.Total(name,model.I(x,model.yDim-1,z)).toDouble()/voxelPop
                }
            }
        }

        rec.Record("EndDay-$roundIndex",model.tick.toDouble())
        return Pair(rec,speciesProps)
    }

    fun TwoDensityInvasion(d1:Double,d2:Double,densityLengths:Int,transProb:Double,initPop:Int,days:Int,stopPop:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val names=Array<String>(25) {"pheno${it%5}-${it/5}"}
        val initProps=DoubleArray(25*5*5) {if(it%25==0) 1.0 else 0.0}
        val (rec1,species1)=_InitDensityInvasionRow(d1,names,initPop,transProb,initProps,densityLengths,-1,null,show,1,null,days,stopPop)
        val (rec2,species2)=_InitDensityInvasionRow(d2,names,initPop,transProb,species1!!,densityLengths,recordFreq,gifName,show,2,rec1,days,stopPop)
        return rec2
    }

    fun TwoDensityInvasion2(d1:Double,d2:Double,densityLengths:Int,transProb:Double,initPop:Int,days:Int,stopPop:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        var onD2=false
        val names=Array<String>(35) {
            when {
                it<25->"pheno${it%5}-${it/5}"
                it<30->"vegf${it-25}"
                else->"cons${it-30}"

            }
        }
        val tube=GenGrid3Ddouble(1,densityLengths*2,1) {x,y,z-> if(y>=densityLengths) d2 else d1}
        val model=MultiSpeciesModel(tube,5,2.0,transProb)
        model.AddBaseParams()
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,1) else null
        OnInitMod(model) {
            val pop=model.GetPopGrid("pheno0-0")
            pop.Divide(pop.I(model.xDim/2,0,model.zDim/2),initPop)
        }
        val rec=LineRecorderMod(model)
        model.Setup()
        for(i in 0 until days) {
            model.Step()
            if(!onD2&&CountPopAbove(model,densityLengths-1,"tumor")>stopPop) {
                rec.Record("d1-Day",model.tick.toDouble())
                for(name in names) rec.Record("d1-$name",CountPopAbove(model,densityLengths-1,name).toDouble())
                onD2=true
            }
            if(onD2&&CountPopAbove(model,densityLengths*2-1,"tumor")>stopPop) {
                rec.Record("d2-Day",model.tick.toDouble())
                for(name in names) rec.Record("d2-$name",CountPopAbove(model,densityLengths*2-1,name).toDouble())
                break
            }
        }
        model.End()
        return rec
    }

    fun CountPopAbove(model:WarVegfPhenos,yStart:Int,name:String):Long {
        var sum=0L
        for(y in yStart until model.yDim) {
            for(x in 0 until model.xDim) {
                for(z in 0 until model.zDim) {
                    sum+=model.Total(name,model.I(x,y,z))
                }
            }
        }
        return sum
    }

    fun PhenoDist(model:WarVegfPhenos):Double {
        return sqrt(model.AvgVegfTotal()*model.AvgVegfTotal()+model.AvgWarTotal()*model.AvgWarTotal())
    }

    fun StackedSpeciesUniform(density:Double,initPopPerPheno:Int,transProb:Double,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density)
        return MultiSpeciesStacked(lung,GetCenter(lung),initPopPerPheno,transProb,days,tumorSize,recordFreq,gifName,show)
    }

    fun StackedSpeciesLungSweep(path:String,x:Int,y:Int,z:Int,sideLen:Int,initPopPerPheno:Int,transProb:Double,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        //val lung=DefaultLungGen(-1.0)
//        LoadLung2("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\TestPatient.csv",30,30,30,65,0,100)
        val lung=LoadLung2(path,sideLen,sideLen,sideLen,x,y,z)
        return MultiSpeciesStacked(lung,GetCenter(lung),initPopPerPheno,transProb,days,tumorSize,recordFreq,gifName,show)
    }

    fun MultiSpeciesLungSweep(path:String,x:Int,y:Int,z:Int,sideLen:Int,initPop:Int,transProb:Double,days:Int,tumorSize:Int,numDivs:Double,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=LoadLung2(path,sideLen,sideLen,sideLen,x,y,z)
        return MultiSpeciesMin(lung,initPop,transProb,days,tumorSize,numDivs,recordFreq,gifName,show)
    }


    fun MultiSpeciesMin(lung:Grid3Ddouble,initPop:Int,transProb:Double,days:Int,tumorSize:Int,numDivs:Double,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val evoSteps=5
        val model=MultiSpeciesModel(lung,evoSteps,2.0,transProb)
        model.AddBaseParams()
        InitCellClump(model,0.0,model.GetPopGrid("pheno0-0")) {dist,ct-> initPop}
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3) else null
        val rec=LineRecorderMod(model)
//        if(numDivs>0) for(i in 0 until evoSteps) for (j in 0 until evoSteps) model.GetPopGrid("pheno$i-$j").TrackDivs()
//        if(numDivs>0) for(i in 0 until evoSteps) for (j in 0 until evoSteps) model.GetPopGrid("pheno$i-$j").TrackDeads()
//        if(numDivs>0) for(i in 0 until evoSteps) for (j in 0 until evoSteps) model.GetPopGrid("pheno$i-$j").TrackMuts()
        model.Setup()
        for(i in 0 until days) {
            model.Step()
            if(tumorSize>0&&GetTumorVol(model)>tumorSize) break
            //if(numDivs>0 && SumDivs(model,false,false,true)>numDivs) break
            if(numDivs>0&&PhenoDist(model)>numDivs) break
        }
        model.End()
        for(i in 0 until evoSteps) for(j in 0 until evoSteps) rec.Record("pheno$i-$j",model.TotalPop("pheno$i-$j").toDouble())
//        rec.Record("muts",SumDivs(model,false,false,true))
        rec.Record("consAvg",model.AvgWarTotal())
        rec.Record("vegfAvg",model.AvgVegfTotal())
        rec.Record("EndDay",model.tick.toDouble())
        var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }
        rec.Record("tumorOcc",agg.toDouble());
        rec.Record("tumorPop",model.TotalPop("tumor").toDouble())
        return rec
    }

    fun MultiSpeciesStacked(lung:Grid3Ddouble,iInit:Int,initPopPerPheno:Int,transProb:Double,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val evoSteps=5
        val model=MultiSpeciesModel(lung,evoSteps,2.0,transProb)
        OnInitMod(model) {for(v in 0 until evoSteps) for(c in 0 until evoSteps) model.GetPopGrid("pheno$v-$c").Divide(iInit,initPopPerPheno)}
//        val layers=TumorLayerFinder(model,"tumor")
//        val rec=RegionRecorderMod(model,layers,Array<String>(16){"-layer$it"}) {layers.Update()}
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3) else null
        val rec=LineRecorderMod(model)
//        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.TotalPop("tumor").toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {
            var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }; agg.toDouble()
        }
//        rec.AddRecording("consAvg",{it%recordFreq==0}) {model.AvgWarTotal()}
//        rec.AddRecording("vegfAvg",{it%recordFreq==0}) {model.AvgVegfTotal()}
//        for(i in 0 until evoSteps) for (j in 0 until evoSteps) rec.AddRecording("pheno$i-$j",{it%recordFreq==0}){model.TotalPop("pheno$i-$j").toDouble()}
        model.Setup()
        for(i in 0 until days) {
            model.Step()
            if(tumorSize>0&&GetTumorVol(model)>tumorSize) break
        }
        model.End()
        for(i in 0 until evoSteps) for(j in 0 until evoSteps) rec.Record("pheno$i-$j",model.TotalPop("pheno$i-$j").toDouble())
        rec.Record("consAvg",model.AvgWarTotal())
        rec.Record("vegfAvg",model.AvgVegfTotal())
        rec.Record("EndDay",model.tick.toDouble())
        return rec
    }

    fun GetTumorVol(model:NSCLC):Int {
        var vol=0
        for(i in model.indices) {
            if(model.Total("tumor",i)>0) vol++
        }
        return vol
    }

    fun WaveLineLung(low:Double,high:Double,waveLength:Int,lungLength:Int)=LineLung(DoubleArray(lungLength) {if(it%(waveLength*2)<waveLength) low else high})

    fun SumDivs(model:WarVegfPhenos,includeDivs:Boolean=true,includeDeaths:Boolean=false,includeMuts:Boolean=false):Double {
        var tot=0.0
        model.IterPhenos {v,c,p->
            for(i in 0 until p.length) {
                if(includeDivs) tot+=p.GetDivCount(i)
                if(includeDeaths) tot+=p.GetDieCount(i)
                if(includeMuts) tot+=p.GetMutCount(i)
            }
        }
        return tot
    }

    fun MultiSpeciesExpt(evoSteps:Int,evoExp:Double,transProb:Double,density:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean,drawBars:Boolean,minMaxDiv:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density,29)
        val model=MultiSpeciesModel(lung,evoSteps,evoExp,transProb,minMaxDiv)
//        val model=MinimalModel(lung)
//        val layers=TumorLayerPhenoRecorder(model,"tumor",List(evoSteps*evoSteps){"pheno${it/evoSteps}-${it%evoSteps}"})
        //       for(i in 0 until evoSteps) for (j in 0 until evoSteps) model.GetPopGrid("pheno$i-$j").TrackDivs()
        model.AddBaseParams()
        val rec=LineRecorderMod(model)
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3,drawBars) else null
        InitCellClump(model,0.0,model.GetPopGrid("pheno0-0")) {dist,ct-> initPop}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.TotalPop("tumor").toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {
            var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }; agg.toDouble()
        }
        rec.AddRecording("consAvg",{it%recordFreq==0}) {model.AvgWarTotal()}
        rec.AddRecording("vegfAvg",{it%recordFreq==0}) {model.AvgVegfTotal()}
//        rec.AddRecording("tumorDivs",{it%recordFreq==0}){SumDivs(model)}
        for(i in 0 until evoSteps) rec.AddRecording("cons$i",{it%recordFreq==0}) {model.TotalPop("cons$i").toDouble()}
        for(i in 0 until evoSteps) rec.AddRecording("vegf$i",{it%recordFreq==0}) {model.TotalPop("vegf$i").toDouble()}
//        for(i in 0 until evoSteps) for (j in 0 until evoSteps) rec.AddRecording("pheno$i-$j",{it%recordFreq==0}){model.TotalPop("pheno$i-$j").toDouble()}
//        for(layer in 0 until 16) for(i in 0 until evoSteps) for (j in 0 until evoSteps)
//            rec.AddRecording("layer$layer-pheno$i-$j",{it%recordFreq==0}) {
//                if(layer==0&&i==0&&j==0) layers.Update()
//                layers.GetLayerCount(layer,i*5+j).toDouble()
//            }

        model.Setup()
//        model.epi.Add(model.center,-model.epi[model.center])
//        model.epi.Update()
        var running=true
        while(running) {
            model.Step()
            var vol=0
            for(i in model.indices) {
                if(model.Total("tumor",i)>0) vol++
            }
            if((tumorSize>0&&vol>=tumorSize)||model.tick>=days) running=false
//            for(i in 0 until evoSteps) for (j in 0 until evoSteps) model.GetPopGrid("pheno$i-$j").ResetCounts()
        }
        model.End()
        return rec
    }

    fun LayerExpt(evoSteps:Int,evoExp:Double,transProb:Double,density:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density,30)
        val model=MultiSpeciesModel(lung,evoSteps,evoExp,transProb)
        val layers=LayerFinder(model) {model.Total("tumor")[it]>0}
//        val layers=TumorLayerPhenoRecorder(model,"tumor",List(evoSteps*evoSteps){"pheno${it/5}-${it%5}"})
        model.AddBaseParams()
        val rec=RegionRecorderMod(model,layers,Array<String>(16) {"-layer$it"}) {layers.Update()}
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3) else null
        InitCellClump(model,0.0,model.GetPopGrid("pheno0-0")) {dist,ct-> initPop}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.TotalPop("tumor").toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {
            var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }; agg.toDouble()
        }
        rec.AddRecording("consAvg",{it%recordFreq==0}) {model.AvgWarTotal()}
        rec.AddRecording("vegfAvg",{it%recordFreq==0}) {model.AvgVegfTotal()}
        rec.AddRegionRecording("consAvg",{it%recordFreq==0},{model.Total("tumor",it).toDouble()}) {var tot=0.0;for(i in 0 until evoSteps) tot+=(model.Total("cons$i",it)*i);tot}
        rec.AddRegionRecording("vegfAvg",{it%recordFreq==0},{model.Total("tumor",it).toDouble()}) {var tot=0.0;for(i in 0 until evoSteps) tot+=(model.Total("vegf$i",it)*i);tot}
        rec.AddRegionRecording("endoAvg",{it%recordFreq==0},{1.0}) {model.Total("endo",it).toDouble()}
        rec.AddRegionRecording("epiAvg",{it%recordFreq==0},{1.0}) {model.Total("epi",it).toDouble()}
        rec.AddRegionRecording("tumorAvg",{it%recordFreq==0},{1.0}) {model.Total("tumor",it).toDouble()}
        for(i in 0 until evoSteps) rec.AddRecording("cons$i",{it%recordFreq==0}) {model.TotalPop("cons$i").toDouble()}
        for(i in 0 until evoSteps) rec.AddRecording("vegf$i",{it%recordFreq==0}) {model.TotalPop("vegf$i").toDouble()}
        for(i in 0 until evoSteps) for(j in 0 until evoSteps) rec.AddRecording("pheno$i-$j",{it%recordFreq==0}) {model.TotalPop("pheno$i-$j").toDouble()}
//        for(layer in 0 until 16) for(i in 0 until evoSteps) for (j in 0 until evoSteps)
//            rec.AddRecording("layer$layer-pheno$i-$j",{it%recordFreq==0}) {
//                if(layer==0&&i==0&&j==0) layers.Update()
//                layers.GetLayerCount(layer,i*5+j).toDouble()
//            }

        model.Setup()
//        model.epi.Add(model.center,-model.epi[model.center])
//        model.epi.Update()
        var running=true
        while(running) {
            model.Step()
            var vol=0
            for(i in model.indices) {
                if(model.Total("tumor",i)>0) vol++
            }
            if((tumorSize>0&&vol>=tumorSize)||model.tick>=days) running=false
        }
        model.End()
        return rec
    }

    fun SetTumorPheno(model:BaseModel,consPheno:Int,vegfPheno:Int) {
        val vegfRate=if(vegfPheno==0) 0.0 else pow(2.0,vegfPheno-1.0)
        val consRate=pow(2.0,consPheno.toDouble())
        model.ChangeParams(model.vegf!!.iProd,P("tumor" to vegfRate*ENDO_RATIO))
        model.ChangeParams(model.o2Consumption!!.irate,P("tumor" to model.GLUC_CONSUMPTION*consRate))
    }

    fun SetTumorPhenoCont(model:BaseModel,consPheno:Double,vegfPheno:Double) {
        val vegfRate=pow(2.0,vegfPheno-1.0)
        val consRate=pow(2.0,consPheno)
        model.ChangeParams(model.vegf!!.iProd,P("tumor" to vegfRate*ENDO_RATIO))
        model.ChangeParams(model.o2Consumption!!.irate,P("tumor" to model.GLUC_CONSUMPTION*consRate))
    }

    fun DefaultRecorder(model:BaseModel,recordFreq:Int):LineRecorderMod {
        val rec=LineRecorderMod(model)
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {model.tumor.OccupiedArea().toDouble()}
        return rec
    }

    fun SingleSpeciesLayers(consPheno:Int,vegfPheno:Int,density:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density,30)
        val model=BaseModel(lung)
        model.AddBaseParams()
        val layers=LayerFinder(model) {model.Total("tumor")[it]>0}
        val rec=RegionRecorderMod(model,layers,Array(16) {"-layer$it"}) {layers.Update()}
        InitCellClump(model,0.0,model.tumor) {d,ct-> initPop}
        var running=true
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,3) else null
        vis?.AddDraw("Layers",{0.0},{20.0},{v,min,max-> CategorialColor(v.toInt())},{i,min,max-> CategorialColor(layers[i])},{layers.Update()})
        model.Setup()
        SetTumorPheno(model,consPheno,vegfPheno)
        while(running) {
            model.Step()
            if(model.tumor.OccupiedArea()>=tumorSize||model.tick>=days) {
                running=false
            }
        }
        rec.RegionRecord("tumor",{1.0}) {model.tumor[it].toDouble()}
        rec.RegionRecord("epi",{1.0}) {model.epi[it].toDouble()}
        rec.RegionRecord("endo",{1.0}) {model.endo[it].toDouble()}
        rec.RegionRecord("o2",{1.0}) {model.o2[it]}
        rec.Record("EndDay",model.tick.toDouble())
        model.End()
        return rec
    }

    fun SingleSpeciesSetScale(scale:Double,consPheno:Int,vegfPheno:Int,density:Double,initPop:Int,days:Int,tumorSize:Double,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density,30)
        val model=BaseModel(lung,scale)
        //model.MOVE_RATE=model.MOVE_RATE*1.0/pow(scale,4.5)
        //model.DIFFUSION=model.DIFFUSION*pow(scale,5.0)
        model.AddBaseParams()
//        val tumorSize=4.0/3*PI*pow(finalRadius*1.0/scale,3.0)
        //val tumorSize=4.0/3*PI*pow(finalRadius*1.0,3.0)
        InitCellClump(model,2.0/scale,model.tumor) {d,ct-> initPop/ct}
        val rec=DefaultRecorder(model,recordFreq)
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,3) else null
        model.Setup()
        SetTumorPheno(model,consPheno,vegfPheno)
        var running=true
        while(running) {
            model.Step()
            if(model.tumor.Pop()>=tumorSize||model.tick>=days) {
                running=false
            }
        }
        model.End()
        return rec
    }

    fun EnviroExpt(evoSteps:Int,evoExp:Double,transProb:Double,density:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density,30)
        val consMin=0.3;
        val consMax=0.3
        val warPhenos=DoubleArray(evoSteps) {pow(evoExp,it.toDouble())}
        val vegfPhenos=DoubleArray(evoSteps) {if(it==0) 0.0 else pow(evoExp,it-1.0)}
        val divPhenos=DoubleArray(evoSteps) {((warPhenos[it])/pow(evoExp,evoSteps-1.0))*(consMax-consMin)+consMin}
        val maxPhenos=DoubleArray(evoSteps) {((warPhenos[it])/pow(evoExp,evoSteps-1.0))*(consMax-consMin)+consMin}
        //hopefully this isn't too important a version
        val model=WarVegfPhenos(lung,vegfPhenos,warPhenos,divPhenos,maxPhenos) {x1,y1,x2,y2-> transProb}
        val layers=EnviroField(model) {
            1
//            var state=0
//            when(model.o2[it]){
//               < 0.6 -> state+=1
//            }
//            if(model.o2[it]>0.6) state+=1
//            else if(model.o2[it])
        }
//        val layers=TumorLayerPhenoRecorder(model,"tumor",List(evoSteps*evoSteps){"pheno${it/5}-${it%5}"})
        model.AddBaseParams()
        val rec=RegionRecorderMod(model,layers,arrayOf("OutsideTumor","NormalEndo","HighEndo")) {layers.Update()}
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,3) else null
        vis?.AddDraw("EnviroVis",{0.0},{2.0},{v,min,max-> CategorialColor(v.toInt())},{i,min,max-> CategorialColor(layers.Get(i))},{layers.Update()})
        InitCellClump(model,0.0,model.GetPopGrid("pheno0-0")) {dist,ct-> initPop}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.TotalPop("tumor").toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {
            var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }; agg.toDouble()
        }
        rec.AddRecording("consAvg",{it%recordFreq==0}) {model.AvgWarTotal()}
        rec.AddRecording("vegfAvg",{it%recordFreq==0}) {model.AvgVegfTotal()}
        rec.AddRegionRecording("consAvg",{it%recordFreq==0},{model.Total("tumor",it).toDouble()}) {var tot=0.0;for(i in 0 until evoSteps) tot+=(model.Total("cons$i",it)*i);tot}
        rec.AddRegionRecording("vegfAvg",{it%recordFreq==0},{model.Total("tumor",it).toDouble()}) {var tot=0.0;for(i in 0 until evoSteps) tot+=(model.Total("vegf$i",it)*i);tot}
        rec.AddRegionRecording("endoAvg",{it%recordFreq==0},{1.0}) {model.Total("endo",it).toDouble()}
        rec.AddRegionRecording("epiAvg",{it%recordFreq==0},{1.0}) {model.Total("epi",it).toDouble()}
        rec.AddRecording("OutsideTumorSize",{it%recordFreq==0}) {layers.EnviroCt(0).toDouble()}
        rec.AddRecording("NormalEndoSize",{it%recordFreq==0}) {layers.EnviroCt(1).toDouble()}
        rec.AddRecording("HighEndoSize",{it%recordFreq==0}) {layers.EnviroCt(2).toDouble()}
        for(i in 0 until evoSteps) rec.AddRecording("cons$i",{it%recordFreq==0}) {model.TotalPop("cons$i").toDouble()}
        for(i in 0 until evoSteps) rec.AddRecording("vegf$i",{it%recordFreq==0}) {model.TotalPop("vegf$i").toDouble()}
//        for(i in 0 until evoSteps) for (j in 0 until evoSteps) rec.AddRecording("pheno$i-$j",{it%recordFreq==0}){model.TotalPop("pheno$i-$j").toDouble()}
//        for(layer in 0 until 16) for(i in 0 until evoSteps) for (j in 0 until evoSteps)
//            rec.AddRecording("layer$layer-pheno$i-$j",{it%recordFreq==0}) {
//                if(layer==0&&i==0&&j==0) layers.Update()
//                layers.GetLayerCount(layer,i*5+j).toDouble()
//            }

        model.Setup()
//        model.epi.Add(model.center,-model.epi[model.center])
//        model.epi.Update()
        var running=true
        while(running) {
            model.Step()
            var vol=0
            for(i in model.indices) {
                if(model.Total("tumor",i)>0) vol++
            }
            if((tumorSize>0&&vol>=tumorSize)||model.tick>=days) running=false
        }
        model.End()
        return rec
    }

    fun WaveLineExpt(minDensity:Double,maxDensity:Double,waveLength:Int,modelLength:Int,evoSteps:Int,evoExp:Double,transProb:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=WaveLineLung(minDensity,maxDensity,waveLength,modelLength)
        val consMin=0.3;
        val consMax=0.1
        val warPhenos=DoubleArray(evoSteps) {pow(evoExp,it.toDouble())}
        //val vegfPhenos=DoubleArray(vegfSteps){if(it==0) 0.0 else pow(2.0,it-2.0)}
        val vegfPhenos=DoubleArray(evoSteps) {if(it==0) 0.0 else pow(evoExp,it.toDouble())}
//        val warPhenos=DoubleArray(warSteps){ exp(Rescale(it.toDouble(),0.0,warSteps-1.0,0.0,ln(warEnd))) }
//        val vegfPhenos=DoubleArray(vegfSteps){exp(Rescale(it.toDouble(),0.0,vegfSteps-1.0,0.0,ln(vegfEnd+1)))-1}
        //NEED TO FIX DIVPHENOS
        val divPhenos=DoubleArray(evoSteps) {((warPhenos[it])/pow(evoExp,evoSteps-1.0))*(consMax-consMin)+consMin}
        val maxPhenos=DoubleArray(evoSteps) {((warPhenos[it])/pow(evoExp,evoSteps-1.0))*(consMax-consMin)+consMin}
        val model=WarVegfPhenos(lung,vegfPhenos,warPhenos,divPhenos,maxPhenos) {x1,y1,x2,y2-> transProb}
        model.AddBaseParams()
        val rec=LineRecorderMod(model)
        val vis=if(show||gifName!=null) EvolutionVis(model,show,gifName,recordFreq,1) else null
        InitCellClump(model,0.0,model.GetPopGrid("pheno0-0"),0,0,0) {dist,ct-> initPop}
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.TotalPop("tumor").toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {
            var agg=0; for(i in model.indices) {
            if(model.Total("tumor",i)>0) agg++
        }; agg.toDouble()
        }
        rec.AddRecording("consAvg",{it%recordFreq==0}) {model.AvgWarTotal()}
        rec.AddRecording("vegfAvg",{it%recordFreq==0}) {model.AvgVegfTotal()}
        for(i in 0 until evoSteps) rec.AddRecording("cons$i",{it%recordFreq==0}) {model.TotalPop("cons$i").toDouble()}
        for(i in 0 until evoSteps) rec.AddRecording("vegf$i",{it%recordFreq==0}) {model.TotalPop("vegf$i").toDouble()}
        model.Setup()
        var running=true
        while(running) {
            model.Step()
            var vol=0
            for(i in model.indices) {
                if(model.Total("tumor",i)>0) vol++
            }
            if(vol>=tumorSize||model.tick>=days) running=false
        }
        model.End()
        return rec

    }

    //NEED TO REFACTOR VEGF
    fun SingleSpeciesExpt(lung:Grid3Ddouble,vegfRate:Double,o2Consumption:Double,minDivO2:Double,maxDivO2:Double,initPop:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean,AddRecs:((rec:LineRecorderMod,recordFreq:Int,model:BaseModel)->Unit)?=null,ChangeParams:((model:BaseModel)->Unit)?=null):LineRecorderMod {
        val model=BaseModel(lung)
        model.AddBaseParams()
        InitCellClump(model,0.0,model.tumor) {dist,ct-> initPop}
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,3) else null
//        vis?.AddDraw("vegf",{0.0},{model.vegf!!.maxCap},{v,min,max->HeatMapParula(v,min,max)},{i,min,max->CustHeatMap(model.Total(model.vegf!!.producer,i)*model.vegf!!.vegfProduction,min,max)})
        val rec=LineRecorderMod(model)
        val layers=LayerFinder(model){model.tumor[it]>0}
//        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
//        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {model.tumor.OccupiedArea().toDouble()}
//        rec.AddRecording("endoPop",{it%recordFreq==0}){model.endo.Pop().toDouble()}
//        rec.AddRecording("centerEndo",{it%recordFreq==0}){model.endo.Get(model.center).toDouble()}
//        rec.AddRecording("centerEpi",{it%recordFreq==0}){model.epi.Get(model.center).toDouble()}
//        rec.AddRecording("centerTumor",{it%recordFreq==0}){model.tumor.Get(model.center).toDouble()}
//        rec.AddRecording("centerO2",{it%recordFreq==0}){model.o2.Get(model.center)}
//        if(AddRecs!=null){
//            AddRecs(rec,recordFreq,model)
//        }
        val doubling=DoublingRecorder(model,100000,"tumor")
        model.Setup()
        if(ChangeParams!=null) {
            ChangeParams(model)
        }
        model.ChangeParams(model.vegf!!.iProd,P("tumor" to vegfRate*ENDO_RATIO))
//        model.vegf!!.vegfProduction=P("tumor" to vegfRate*ENDO_RATIO,"any" to 0.0)
        model.ChangeParams(model.o2Consumption!!.irate,P("tumor" to model.GLUC_CONSUMPTION*o2Consumption))
        model.ChangeParams(model.o2Growth!!.iStartDiv,P("tumor" to minDivO2))
        model.ChangeParams(model.o2Growth!!.iMaxDiv,P("tumor" to maxDivO2))
//        model.ChangeParams(model.o2Growth!!.iMaxDivRate,P("epi" to normalGrowth))
//        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to normalGrowth))
//        model.ChangeParams(model.capGrowth!!.iGrowth,P("epi" to normalGrowth, "endo" to normalGrowth))

        var running=false
        while(model.tick<days) {
            if(tumorSize>0&&model.tumor.OccupiedArea()>=tumorSize) break
            model.Step()
        }
        rec.Record("EndDay",model.tick.toDouble())
        layers.Update()
        val layerAvgs=layers.GetLayerAvgStats {model.Total("any")[it].toDouble()}
        rec.Record("MiddleDensity",layerAvgs[layerAvgs.size-1])
        doubling.RecordDoublingDays(rec)
        model.End()
        return rec
    }

    fun SingleSpeciesMooreProb(mooreProb:Double,density:Double,vegfPheno:Int,consPheno:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean,drawBars:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density)
        val model=BaseModel(lung)
        model.AddBaseParams()
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,1,drawBars) else null
        InitCellClump(model,0.0,model.tumor) {dist,ct-> 1000}
        val rec=LineRecorderMod(model)
        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {model.tumor.OccupiedArea().toDouble()}
        model.Setup()
        SetTumorPheno(model,vegfPheno,consPheno)
//        model.movement!!.mooreProb=mooreProb
        while(model.tick<days) {
            if(tumorSize>0&&model.tumor.OccupiedArea()>=tumorSize) break
            model.Step()
        }
        model.End()
        return rec
    }


    fun WoundHealingTest(lungPath:String,endoDivProb:Double,woundRad:Double,density:Double,days:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=if(density<0.0) LoadLungDcmTif(lungPath).dcm else GenGrid3Ddouble(29,29,29) {i-> density}
        val model=BaseModel(lung)
        model.AddBaseParams()
        val rec=LineRecorderMod(model)
        val vis=DefaultVisNoTumor(model,show,gifName,recordFreq,3)
        rec.AddRecording("endoPop",{recordFreq>0&&it%recordFreq==0},{model.endo.Pop().toDouble()})
        rec.AddRecording("epiPop",{recordFreq>0&&it%recordFreq==0},{model.epi.Pop().toDouble()})
        rec.AddRecording("endoMin",{recordFreq>0&&it%recordFreq==0},{model.endo.fold(model.VOXEL_CAPACITY) {acc,i-> min(acc,model.endo[i].toDouble())}})
        rec.AddRecording("epiMin",{recordFreq>0&&it%recordFreq==0},{model.epi.fold(model.VOXEL_CAPACITY) {acc,i-> min(acc,model.epi[i].toDouble())}})
        model.Setup()
        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to endoDivProb))
        val woundHood=SphereHood(true,woundRad)
        model.ApplyHood(woundHood,model.center) {x,y,z->
            val i=model.I(x,y,z)
            model.endo.AddAgents(i,-model.endo[i])
            model.epi.AddAgents(i,-model.epi[i])
        }
        model.endo.Update()
        model.epi.Update()
        for(i in 0 until days) {
            model.Step()
        }
        model.End()
        return rec
    }

    fun SingleSpeciesExample(lungPath:String,days:Int,recordFreq:Int,gifName:String?,show:Boolean):LineRecorderMod {
        val lung=LoadLungDcmTif(lungPath).dcm
        val model=BaseModel(lung)
        model.AddBaseParams()
        val vis=DefaultVis(model,show,gifName,recordFreq,3)
        val layers2=LayerFinder(model) {model.epi[it]>model.VOXEL_CAPACITY/2}
        Save3D(model,1000,1000,gifName!!,{it%recordFreq==0},null) {i,x,y,z->
                val pop=model.Total("tumor",i)
                val density=pop/(model.VOXEL_CAPACITY*1.0)
                //val color=HeatMapJet(cons/(cons+vegf),0.0,1.0)
            //if(layers2[i]==1) RGBA(0.0,1.0,0.0,0.05)
            if(layers2[i]==1) RGBA(0.0,1.0,0.0,1.0)
            else if(z==15) RGBA(1.0,0.0,1.0,0.25)
            else RGBA(0.0,0.0,0.0,0.0)
        }
        InitCellClump(model,0.0,model.tumor) {dist,ct-> 1000}
        val rec=LineRecorderMod(model)
        rec.AddRecording("tumorPop",{recordFreq>0&&it%recordFreq==0}){model.tumor.Pop().toDouble()}
        model.Setup()
        for(i in 0 until days) {
            layers2.Update()
            model.Step()
        }
        model.End()
        return rec
    }


    fun WarburgCenteredTime(divRate1:Double,migRate1:Double,o2Consumption1:Double,minDivO21:Double,divRate2:Double,migRate2:Double,o2Consumption2:Double,minDivO22:Double,vegfRate:Double,mutProb:Double,density:Double,epiDensityExp:Double,recordFreq:Int,gifName:String?,show:Boolean,initTumor:Int,initWarburg:Int,days:Int):LineRecorderMod {
        val model=WarburgModel(o2Consumption2,minDivO22,mutProb,density,recordFreq,gifName,show)
        model.CenteredClumps(initTumor,initWarburg)
        model.Setup()
        for(i in 0 until days) model.Step()
        model.End()
        return model.rec
    }

    fun Warburg(o2Consumption2:Double,minDivO22:Double,mutProb:Double,density:Double,epiDensityExp:Double,recordFreq:Int,gifName:String?,show:Boolean,initTumor:Int,initWarburg:Int,days:Int,vol:Int):LineRecorderMod {
        val model=WarburgModel(o2Consumption2,minDivO22,mutProb,density,recordFreq,gifName,show)
        model.CenteredClumps(initTumor,initWarburg)
        model.Setup()
        while((vol<0||model.WarburgVol()<vol)&&(days<0||model.tick<days)) model.Step()
        model.End()
        return model.rec
    }

    fun WarburgFullTumor(divRate1:Double,migRate1:Double,o2Consumption1:Double,minDivO21:Double,divRate2:Double,migRate2:Double,o2Consumption2:Double,minDivO22:Double,vegfRate:Double,mutProb:Double,density:Double,epiDensityExp:Double,recordFreq:Int,gifName:String?,show:Boolean,initTumor:Int,initWarburg:Int,warburgRad:Double):LineRecorderMod {
        val model=WarburgModel(o2Consumption2,minDivO22,mutProb,density,recordFreq,gifName,show)
        InitCellClump(model,warburgRad,model.warburg) {dist,ct-> (initWarburg/ct)+1}
        InitCells(model,model.tumor) {i,x,y,z->
            initTumor
        }
        model.Setup()
        model.ChangeParams(model.deathRates!!.iDeath,P("epi" to 1.0,"any" to DEATH_RATE))
        for(i in 0 until 500) model.Step()
        model.End()
        return model.rec
    }

    fun WarburgLateAdd(divRate1:Double,migRate1:Double,o2Consumption1:Double,minDivO21:Double,divRate2:Double,migRate2:Double,o2Consumption2:Double,minDivO22:Double,vegfRate:Double,mutProb:Double,density:Double,epiDensityExp:Double,recordFreq:Int,gifName:String?,show:Boolean,initTumor:Int,initWarburg:Int,days:Int,vol:Int,warburgDay:Int):LineRecorderMod {
        val model=WarburgModel(o2Consumption2,minDivO22,mutProb,density,recordFreq,gifName,show)
        model.CenteredClumps(initTumor,0)
        model.Setup()
        while((vol<0||model.WarburgVol()<vol)&&(days<0||model.tick<days)) {
            if(model.tick==warburgDay) {
                model.warburg.AddAgentsCentered(initWarburg)
            }
            model.Step()
        }
        model.End()
        return model.rec
    }


    fun DensityGrowthComparison(d1:Double,d2:Double,consPheno:Int,vegfPheno:Int,initPop:Int,days:Int,recordFreq:Int,gifName:String?,show:Boolean):RegionRecorderMod {
        val regionMap=GenGrid3Dint(30,30,30) {x,y,z-> if(y>14) 0 else 1}
        val lung=GenGrid3Ddouble(30,30,30) {x,y,z-> if(regionMap.Get(x,y,z)==0) d1 else d2}
        val model=BaseModel(lung)
        model.AddBaseParams()
        val rec=RegionRecorderMod(model,regionMap,arrayOf("-d1","-d2"),null)
        rec.AddRegionRecording("tumorPop",{it%recordFreq==0}) {model.tumor[it].toDouble()}
        rec.AddRegionRecording("tumorOcc",{it%recordFreq==0}) {if(model.tumor[it]>0) 1.0 else 0.0}
        val vis=DefaultVis(model,show,gifName,recordFreq,3)
        InitCells(model,model.tumor) {i,x,y,z-> if(x==15&&z==15&&(y==14||y==15)) initPop else 0}
        model.Setup()
        SetTumorPheno(model,consPheno,vegfPheno)
        var running=true
        for(i in 0 until days) {
            if(running==false) break
            model.Step()
            model.ForEdge() {i,x,y,z-> if(model.tumor.Get(i)>0) running=false}
        }
        model.End()
        return rec
    }

    fun TestNN3D(density:Double,tickMin:Int,tickMax:Int,tumorPosSquarePad:Int):ModelOutput {
        val lung=if(density<0.0) LoadLungDefault(30) else GenGrid3Ddouble(30,30,30) {i-> density}
        val G=BaseModel(lung)
        G.AddBaseParams()
//        DefaultVis(G,true,null,-1,7)
        InitCellClump(G,0.0,G.tumor,G.rng.Int(G.xDim-tumorPosSquarePad*2)+tumorPosSquarePad,G.rng.Int(G.yDim-tumorPosSquarePad*2)+tumorPosSquarePad,G.rng.Int(G.zDim-tumorPosSquarePad*2)+tumorPosSquarePad) {dist,ct-> 1000}
        G.Setup(10)
        for(i in 0 until G.rng.Int(tickMax-tickMin)+tickMin) {
            G.Step()
        }
        return ModelOutput(DoubleArray(G.length) {G.Total("any",it).toDouble()},G.tumor.OccupiedArea().toDouble())
    }

    fun SimpleTestModel(moveRate:Double,prolifRate:Double,moveExp:Double,scalar12:Double,scalar8:Double,initPop:Int,days:Int,tumorSize:Int,gifName:String?,recordFreq:Int,show:Boolean):LineRecorderMod {
        val model=NSCLC(30,30,30)
        val cells=model.GenPopGrid(listOf("cell","any"),26)
        val capCalc=CapacityCalc(model,model.VOXEL_CAPACITY,1.0/moveExp)
        val center=model.I(model.xDim/2,model.yDim/2,model.zDim/2)
        InitCellClump(model,0.0,cells,model.xDim/2,model.yDim/2,model.zDim/2) {dst,ct-> initPop}
        DensityFunctionMoveHeterogenous(model,P("any" to moveRate),1.0,scalar12,scalar8) {
            1.0-pow(it,1.0/moveExp)
        }
        LogisticGrowth(model,P("any" to prolifRate),capCalc)
//        RandomDeath(model,deathRates=P("any" to 0.0))
        if(show||gifName!=null) {
            val vis=Vis2D(model,VisLayersGen(model.zDim,7),3,show,gifName,recordFreq,false)
            vis.AddDraw("cells",{0.0},{model.VOXEL_CAPACITY},Util::HeatMapParula,{i,min,max-> CustHeatMap(cells[i].toDouble(),min,max)})
        }
        val rec=LineRecorderMod(model)
        rec.AddRecording("Pop",{it%recordFreq==0}) {cells.Pop().toDouble()}
        rec.AddRecording("Occ",{it%recordFreq==0}) {cells.OccupiedArea().toDouble()}
        rec.AddRecording("RadAvg",{it%recordFreq==0}) {cells.fold(0.0) {acc,i-> cells.Dist(i,center)}/(cells.OccupiedArea())}
        model.Setup()
        val timer=TickTimer()
        for(i in 0 until days) {
            model.Step()
            if(cells.OccupiedArea()>tumorSize) break
        }
        rec.Record("LastRadAvg",cells.fold(0.0) {acc,i-> cells.Dist(i,center)}/(cells.OccupiedArea()))
        ModelTo3DCSV(model,"3Dtest.csv") {if(cells[it]>0) RGBA(1.0,0.0,0.0,1.0) else 0}
        model.End()
        return rec
    }

    fun PseudoPdeTest(prolifRate:Double,move6:Double,move12:Double,move8:Double,gifName:String?,recordFreq:Int,show:Boolean,detectableSize:Double):SimpleRecorder {
        val drawLayers=if(show||gifName!=null) intArrayOf(6,14,22) else null
        val pde=PseudoPDE(29,29,29,drawLayers,2,show)
        val rec=SimpleRecorder()
        pde.Run(prolifRate,move6,move6*move12,move6*move8,6000.0,1E-6,detectableSize,gifName,recordFreq)
        rec.Record("MaxRad",pde.MaxRadius(1E-6))
        for(i in 0 until pde.doublings.size) {
            rec.Record("doubling$i",pde.doublings[i].toDouble())
        }
        return rec
    }

    fun SingleSpeciesDoublingTime(density:Double,vegfPheno:Int,consPheno:Int,detectableSize:Int,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean,drawBars:Boolean):LineRecorderMod {
        val lung=DefaultLungGen(density,30)
        val model=BaseModel(lung,1.0)
        model.AddBaseParams()
        val doubling=DoublingRecorder(model,detectableSize,"tumor")
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,3,drawBars,4) else null
        val rec=LineRecorderMod(model)
        if(show) {
            rec.AddRecording("TumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
            Save3D(model,1000,1000,gifName!!,{it%recordFreq==0}) {i,x,y,z->
                val tot=model.Total("any",i)
                //if(tot>model.VOXEL_CAPACITY/2.0) RGBA(model.tumor[i].toDouble()/tot,model.epi[i].toDouble()/tot,model.endo[i].toDouble()/tot,tot/model.VOXEL_CAPACITY-0.5)
                if(tot>model.VOXEL_CAPACITY/2.0) RGBA(model.tumor[i].toDouble()/tot,model.epi[i].toDouble()/tot,model.endo[i].toDouble()/tot,1.0)
                else RGBA(0.0,0.0,0.0,0.0)
            }
        }
        InitCellClump(model,0.0,model.tumor) {dist,ct-> 1000}
//        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
//        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {model.tumor.OccupiedArea().toDouble()}
        model.AddMod(OnDivDeath(model) {if(model.tumor.Pop()==0L) model.tumor.Add(model.center,1)})
        model.Setup()
        val layers=LayerFinder(model){model.tumor[it]>0}
//        model.ChangeParams(model.movement!!.iDScalar,P("tumor" to migRate*scaleFactor*scaleFactor))
//        model.ChangeParams(model.o2Growth!!.iMaxDivRate,P("tumor" to divRate,"epi" to normalDivRate))
//        model.ChangeParams(model.capGrowth!!.iGrowth,P("tumor" to divRate,"epi" to normalDivRate,"endo" to normalDivRate))
//        model.ChangeParams(model.deathRates!!.iDeath,P("tumor" to deathRate))
//        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to normalDivRate))
        //TO MAKE IT MORE LIKE THE PDE
//        model.ChangeParams(model.deathRates!!.iDeath,P("epi" to 1.0))
//        model.GLUC_PRODUCTION*=100
        //
//        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to divRate*0.2))
        SetTumorPheno(model,consPheno,vegfPheno)
//        model.movement!!.mooreProb=mooreProb
        while(model.tick<days) {
            if(tumorSize>0&&model.tumor.OccupiedArea()>=tumorSize) break
            model.Step()
        }
        rec.Record("EndDay",if(model.tumor.Pop()==0L) 0.0 else model.tick.toDouble())
        layers.Update()
        val layerAvgs=layers.GetLayerAvgStats {model.Total("any")[it].toDouble()}
        rec.Record("CenterDensity",layerAvgs[layerAvgs.size-1]/model.VOXEL_CAPACITY)
        doubling.RecordDoublingDays(rec)
        model.End()
        return rec
    }

    fun RunABM_PDE(sideLen:Int,moveRate:Double,viscosity:Double,prolifRate:Double,steps:Int,saveFreq:Int,recFreq:Int,show:Boolean,gifName:String?,stopVol:Double,initPop:Double,visScale:Int):LineRecorderMod? {
        val model=ABM_PDE(sideLen,moveRate,viscosity,prolifRate,(initPop*1E6).toInt(),show,saveFreq,recFreq,visScale,gifName)
        model.Run(steps,stopVol)
        return model.rec
    }

//    fun ThesisCircTest(sideLen:Int,moveRate:Double,viscosity:Double,prolifRate:Double,steps:Int,saveFreq:Int,recFreq:Int,show:Boolean,gifName:String?,stopVol:Double,initPop:Double,visScale:Int):LineRecorderMod?{
//        val lung=DefaultLungGen(0.1,30*sideLen)
//        val model=BaseModel(lung,1.0)
//        model.AddBaseParams()
//        InitCells(model,model.tumor) {i,x,y,z->
//            if(i==model.I(model.xDim/2,model.yDim/2,model.zDim/2)) (initPop*1E6).toInt()
//            else 0
//        }
//        model.Setup(10)
//
//    }

    fun SingleSpeciesCircularity(sideLen:Int,viscosity:Double,density:Double,vegfPheno:Int,consPheno:Int,steps:Int,saveFreq:Int,recFreq:Int,show:Boolean,gifName:String?,stopVol:Double,initPop:Double,visScale:Int):LineRecorderMod {
        val lung=DefaultLungGen(density,sideLen)
        val model=BaseModel(lung,1.0)
        var vol=0.0
        model.AddBaseParams()
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,saveFreq,3,false,visScale) else null
        InitCellClump(model,0.0,model.tumor) {dist,ct-> (initPop*model.VOXEL_CAPACITY).toInt()}
        val rec=LineRecorderMod(model)
        rec.AddRecording("RV_Ratio",{it%recFreq==0}) {
            //val (circ,volume)=CircularityTest2(this,2.0,layers){i->cells[i]>0}
            val (circ,volume)=CircularityTest(model) {i-> model.tumor[i]>0}
            vol=volume
            circ
        }
//        rec.AddRecording("tumorPop",{it%recordFreq==0}) {model.tumor.Pop().toDouble()}
//        rec.AddRecording("tumorOcc",{it%recordFreq==0}) {model.tumor.OccupiedArea().toDouble()}
        model.AddMod(OnDivDeath(model) {if(model.tumor.Pop()==0L) model.tumor.Add(model.center,1)})
        model.Setup()
//        model.ChangeParams(model.movement!!.iDScalar,P("tumor" to 0.25))
        model.movement!!.scalar12=viscosity
        model.movement!!.scalar6=1-4*viscosity
        //TO MAKE IT MORE LIKE THE PDE
//        model.ChangeParams(model.deathRates!!.iDeath,P("epi" to 1.0))
//        model.GLUC_PRODUCTION*=100
        //
//        model.ChangeParams(model.endoGrowth!!.iGrowth,P("endo" to divRate*0.2))
        SetTumorPheno(model,consPheno,vegfPheno)
//        model.movement!!.mooreProb=mooreProb
        while(model.tick<steps) {
            if(model.tumor.OccupiedArea()>=stopVol*model.length) break
            model.Step()
        }
        rec.Record("finalDay",model.tick.toDouble())
        model.End()
        return rec
    }

    fun GetTifVol(tif:Grid3Ddouble):Int {
        var sum=0
        for(i in tif.indices) if(tif[i]>0) sum++
        return sum
    }

    fun GetTumorVol(tumor:PopGrid,cutoff:Int):Int {
        var sum=0
        for(i in tumor.indices) if(tumor[i]>cutoff) sum++
        return sum
    }

    fun CheckOverlap(tumor:PopGrid,tif0:Grid3Ddouble,tif1:Grid3Ddouble,thresh:Int):Double {
        //get ratio of correct vs incorrect
        var pos=0
        var tot=0
        for(i in tif0.indices) {
            if(tif0[i]<=0) {
                if(tumor[i]>thresh) {
                    tot+=1
                    if(tif1[i]>0) {
                        pos+=1
                    }
                }
            }
        }
        if(pos==0) return 0.0
        return pos.toDouble()/tot
    }

    data class ModelDcmLayers(val modelLayers:DoubleArray,val modelLayerCounts:IntArray,val dcmLayers:DoubleArray,val dcmLayerCounts:IntArray)

    fun ModelVsDcmLayers(model:BaseModel,data:DcmTif,modelLF:LayerFinder,dcmLF:LayerFinder):ModelDcmLayers {
        modelLF.Update()
        dcmLF.Update()
        val outModel=modelLF.GetLayerAvgStats {model.Total("any")[it].toDouble()/model.VOXEL_CAPACITY}
        val ctModel=modelLF.GetLayerCounts()
        val outDcm=dcmLF.GetLayerAvgStats {data.dcm.Get(it)}
        val ctDcm=dcmLF.GetLayerCounts()
        return ModelDcmLayers(outModel,ctModel,outDcm,ctDcm)
    }

    fun TumorVsDcmAnalysis(model:BaseModel,maxLayers:Int,dcm0:DcmTif,dcmt:DcmTif,modelLayers:LayerFinder,dcmLayers:LayerFinder,cutoff:Int,time:String,rec:LineRecorderMod) {
        rec.Record("Overlap$time",CheckOverlap(model.tumor,dcm0.tif,dcmt.tif,cutoff))
        rec.Record("Check${time}Day",model.tick.toDouble())
        val layers=ModelVsDcmLayers(model,dcmt,modelLayers,dcmLayers)
        for(i in 0 until maxLayers+1) {
            if(i<layers.dcmLayers.size) rec.Record("DcmLayer${time}_${i}",layers.dcmLayers[i])
            else rec.Record("DcmLayer${time}_${i}",-1.0)
        }
        for(i in 0 until maxLayers+1) {
            if(i<layers.dcmLayers.size) rec.Record("DcmLayerCt${time}_${i}",layers.dcmLayerCounts[i].toDouble())
            else rec.Record("DcmLayerCt${time}_${i}",-1.0)
        }
        for(i in 0 until maxLayers+1) {
            if(i<layers.modelLayers.size) rec.Record("TumorLayer${time}_${i}",layers.modelLayers[i])
            else rec.Record("TumorLayer${time}_${i}",-1.0)
        }
        for(i in 0 until maxLayers+1) {
            if(i<layers.modelLayers.size) rec.Record("TumorLayerCt${time}_${i}",layers.modelLayerCounts[i].toDouble())
            else rec.Record("TumorLayerCt${time}_${i}",-1.0)
        }
    }

    fun ScoreModel(avgsTumor:DoubleArray,avgsPatient:DoubleArray,endDayPatient:Int,endDayNormal:Int,modelTumor:PopGrid,tif:Grid3Ddouble,tumorSize:Int,rec:LineRecorderMod) {
        val maxLayers=max(avgsTumor.size,avgsPatient.size)
        var layerDiff=0.0
        for(i in 1 until maxLayers)
            if(avgsTumor.size>i && avgsPatient.size>i)layerDiff+=abs(avgsTumor[i]-avgsPatient[i])
            else layerDiff+=1
        layerDiff/=(maxLayers-1)

        val dayScore=min(1.0-abs(endDayPatient-endDayNormal).toDouble()/endDayNormal,1.0)
//        if(dayScore==0.0)layerDiff=1.0
        rec.Record("layerScore",1-layerDiff)
        rec.Record("dayScore",dayScore)

        var intersection=0
        var union=0
        for(i in 0 until tif.length){
            if(modelTumor[i]>tumorSize || tif[i]>0) intersection++
            if(modelTumor[i]>tumorSize && tif[i]>0) union++
        }
        rec.Record("jaccardIndex",union.toDouble()/intersection)
    }

//    fun ScoreModel(tumorLayers:LayerFinder,normalLayers:LayerFinder,model:BaseModel,tif0:Grid3Ddouble,tif1:Grid3Ddouble,dcm1:Grid3Ddouble,endDayTumor:Int,endDayNormal:Int,rec:LineRecorderMod) {
//        var pos=0; var neg=0
//        for(i in tumorLayers.indices) if(tumorLayers[i]>0&&tif0[i]<=0) if(tif1[i]>0) pos+=1 else neg+=1
//        val overlapScore=pos.toDouble()/(pos+neg)
//        rec.Record("overlapScore",overlapScore)
//
//        val maxLayers=min(tumorLayers.maxLayer,normalLayers.maxLayer)
//        val layerRecTumor=DoubleArray(maxLayers)
//        val tumorLayerRec=tumorLayers.GetLayerAvgStats {model.Total("any")[it].toDouble()/(model.VOXEL_CAPACITY*4.0/5)}
//        val normalLayerRec=normalLayers.GetLayerAvgStats {dcm1[it]}
//        val endLayer=min(tumorLayerRec.size,normalLayerRec.size)
//        var layerScore=0.0
//        for(i in 1 until endLayer) layerScore+=abs(normalLayerRec[i]-tumorLayerRec[i])
//        layerScore/=endLayer-1
//        rec.Record("layerScore",layerScore)
//
//        val dayScore=min(1.0-abs(endDayTumor-endDayNormal)/endDayNormal,1.0)
//        rec.Record("dayScore",dayScore)
//    }

    fun DcmGrowthCheck(beginning:DcmTif,end:DcmTif,begLayers:LayerFinderRev,nCheck:Int,cutoffs:DoubleArray):Pair<IntArray,IntArray> {
        val categoryCounts=IntArray(cutoffs.size+1)
        val categoryGrowths=IntArray(cutoffs.size+1)
        for(i in beginning.dcm.indices){
            var iCutoff=cutoffs.size
            if(begLayers[i] in 1..nCheck) {
                for(j in cutoffs.indices) {
                    if(beginning.dcm[i]<cutoffs[j]) {
                        iCutoff=j
                        break
                    }
                }
                categoryCounts[iCutoff]++
                if(end.tif[i]>0) categoryGrowths[iCutoff]++
            }
        }
        return Pair(categoryCounts,categoryGrowths)
    }

    fun GetDcmLayers(path:String,yearSetting:Int):SimpleRecorder {
        val cutoffs=doubleArrayOf(0.1,0.15,0.2)
        val beginning=if(yearSetting==0||yearSetting==1||yearSetting==3) LoadLungDcmTif("${path}_0.dat") else LoadLungDcmTif("${path}_365.dat")
        val end=if(yearSetting==0||yearSetting==2||yearSetting==3) LoadLungDcmTif("${path}_731.dat") else LoadLungDcmTif("${path}_365.dat")
        val rec=SimpleRecorder()
        val layersBeg=LayerFinder(beginning.dcm.xDim,beginning.dcm.yDim,beginning.dcm.zDim){beginning.tif[it]>0}
        val layersEnd=LayerFinder(end.dcm.xDim,end.dcm.yDim,end.dcm.zDim){end.tif[it]>0}
        val layersRevBeg=LayerFinderRev(beginning.dcm.xDim,beginning.dcm.yDim,beginning.dcm.zDim){beginning.tif[it]>0}
        layersRevBeg.Update()
        val normAvgs=layersRevBeg.GetLayerAvgs {i->beginning.dcm[i]}
        for(i in 0 until 4) rec.Record("normalAvg${i}",normAvgs[i])
        var overlapDensityBeg=0.0
        var overlapDensityEnd=0.0
        var count=0
        for(i in beginning.dcm.indices){
            if(beginning.tif[i]>0 && end.tif[i]>0){
                overlapDensityBeg+=beginning.dcm[i]
                overlapDensityEnd+=end.dcm[i]
                count++
            }
        }
        rec.Record("overlapDensityBeg",overlapDensityBeg/count)
        rec.Record("overlapDensityEnd",overlapDensityEnd/count)
        rec.Record("normalAvgAll",layersRevBeg.MultiLayerAvg(1,3){i->beginning.dcm[i]})
        layersBeg.Update()
        layersEnd.Update()
        val avgsBeg=layersBeg.GetLayerAvgStats {i-> beginning.dcm[i]}
        val avgsEnd=layersEnd.GetLayerAvgStats {i-> end.dcm[i]}
        for(i in 0 until 15) {
            if(i<avgsBeg.size) rec.Record("dcmStart~${i}",avgsBeg[i])
            else rec.Record("dcmStart~${i}",-1.0)
        }
        for(i in 0 until 15) {
            if(i<avgsEnd.size) rec.Record("dcmEnd~${i}",avgsEnd[i])
            else rec.Record("dcmEnd~${i}",-1.0)
        }
        var sum=0.0; var ct=0.0
        for(i in beginning.tif.indices) if(beginning.tif[i]>0) sum+=beginning.dcm[i]
        rec.Record("begDensitySum",sum)
        sum=0.0
        for(i in end.tif.indices) if(end.tif[i]>0) sum+=end.dcm[i]
        rec.Record("endDensitySum",sum)
        val (counts,growths)=DcmGrowthCheck(beginning,end,layersRevBeg,3,cutoffs)
        for(i in counts.indices)  rec.Record("densityCount~${if(i<cutoffs.size)cutoffs[i] else 1.0}",counts[i].toDouble())
        for(i in counts.indices)  rec.Record("densityGrowth~${if(i<cutoffs.size)cutoffs[i] else 1.0}",growths[i].toDouble())
        return rec
    }

    fun SingleSpeciesPatientGA(path:String,yearSetting:Int,tumorSize:Int,days:Int,vegfPheno:Double,consPheno:Double,divRate:Double,moveRate:Double,savePath:String?,recordFreq:Int):LineRecorderMod {
        val divRateConverted=pow(10.0,divRate)
        val moveRateConverted=pow(10.0,moveRate)
        if(yearSetting==0) throw IllegalArgumentException("GA algo only does one timepoint at a time! no 0 yearSetting!")
        val beginning=if(yearSetting==0||yearSetting==1||yearSetting==3) LoadLungDcmTif("${path}_0.dat") else LoadLungDcmTif("${path}_365.dat")
        val end=if(yearSetting==0||yearSetting==2||yearSetting==3) LoadLungDcmTif("${path}_731.dat") else LoadLungDcmTif("${path}_365.dat")
        val endVol=GetTifVol(end.tif)
        val surrounding=GetMedianDensityAroundTumor(beginning)
        val lt=SeparateTumorLungCutoff(beginning,surrounding)
        val model=BaseModel(lt.lung)
        model.AddBaseParams()
        InitCells(model,model.tumor) {i,x,y,z-> model.DensityToCells(lt.tumor[i])}
        val tumorOutline=LayerFinder(model) {model.tumor[it]>tumorSize}
        val normalOutline=LayerFinder(model) {model.epi[it]>200000}
        val tumorEnd=LayerFinder(model) {end.tif[it]>0}
        val rec=LineRecorderMod(model)
        if(savePath!=null) {
            val vis= DefaultVis(model,true,savePath,recordFreq,3)
            vis?.AddDraw("Scans",{0.0},{4.0},{v,min,max->BLACK},{ i,min,max->

                val blue=if(end.tif[i]>0) 1.0 else 0.0
                val red=if(model.tumor[i]>tumorSize) 1.0 else 0.0
                RGB(red,red,red+blue)
                //if(model.tumor[i]>100000) WHITE
                //else if(day365.tif[i]>0) RED
                //else if(day731.tif[i]>0) BLUE
                //else BLACK

            })
            val saver3D=Save3D(model,1000,1000,savePath,{recordFreq>0&&it%recordFreq==0},null) {i,x,y,z->
                if(normalOutline[i]==1) {
                    RGBA(0.0,1.0,0.0,0.1)
//                } else if(tumorEnd[i]==1) {
//                    RGBA(0.0,0.0,1.0,0.05)
                } else if(model.tumor[i]>10000) {
                    RGBA(1.0,1.0,1.0,1.0)
                } else RGBA(0.0,0.0,0.0,0.0)
            }
        }
        model.Setup()
        SetTumorPhenoCont(model,consPheno,vegfPheno)
        model.ChangeParams(model.movement!!.iDScalar,P("tumor" to moveRateConverted))
        model.ChangeParams(model.capGrowth!!.iGrowth,P("tumor" to divRateConverted))
        model.ChangeParams(model.o2Growth!!.iMaxDivRate,P("tumor" to divRateConverted))
        model.InstantEndo()
        var done=false
        tumorOutline?.Update()
        tumorEnd?.Update()
        while(model.tick<days) {
            model.Step()
            tumorOutline?.Update()
            normalOutline?.Update()
            if(GetTumorVol(model.tumor,tumorSize)>=endVol) {
                break
            }
        }
        tumorOutline?.Update()
        tumorEnd?.Update()
        val avgsTumor=tumorOutline.GetLayerAvgStats {i-> model.Total("any")[i].toDouble()/model.VOXEL_CAPACITY}
        val avgsDcm=tumorEnd.GetLayerAvgStats {i-> end.dcm[i]}
        for(i in 0 until 15) {
            if(i<avgsTumor.size) rec.Record("tumorLayer~${i}",avgsTumor[i])
            else rec.Record("tumorLayer~${i}",-1.0)
        }
        for(i in 0 until 15) {
            if(i<avgsDcm.size) rec.Record("dcmLayer~${i}",avgsDcm[i])
            else rec.Record("dcmLayer~${i}",-1.0)
        }
        rec.Record("endDay",model.tick.toDouble())
        ScoreModel(avgsTumor,avgsDcm,model.tick,365,model.tumor,end.tif,tumorSize,rec)
        //ScoreModel(avgsTumor,avgsDcm,model.tick,50,model.tumor,end.tif,tumorSize,rec)
        model.End()
        return rec
    }

//Setting: 0-> 2 year, 1->0 to 365 2->365 to 731, 3-> 0 to 731
    fun SingleSpeciesPatient(path:String,vegfPheno:Double,consPheno:Double,divRate:Double?,moveRate:Double?,days:Int,tumorSize:Int,recordFreq:Int,gifName:String?,show:Boolean,yearSetting:Int):LineRecorderMod {
        val beginning=if(yearSetting==0||yearSetting==1||yearSetting==3)LoadLungDcmTif("${path}_0.dat")else LoadLungDcmTif("${path}_365.dat")
        val middle=if(yearSetting==0)LoadLungDcmTif("${path}_365.dat")else null
        val middleVol=if(yearSetting==0)GetTifVol(middle!!.tif)else null
        val end=if(yearSetting==0||yearSetting==2||yearSetting==3)LoadLungDcmTif("${path}_731.dat")else LoadLungDcmTif("${path}_365.dat")
        val endVol=GetTifVol(end.tif)
        //val surrounding=GetMedianDensityAroundTumor(day0)
        val surrounding=GetMedianDensityAroundTumor(beginning)
//        val inside=GetMeanDensityInsideTumor(day0)
//        val lt=SeparateTumorLungCutoff(day0,(inside-surrounding)/inside)
        val lt=SeparateTumorLungCutoff(beginning,surrounding)
        val model=BaseModel(lt.lung)
        model.AddBaseParams()
        InitCells(model,model.tumor){i, x, y, z -> model.DensityToCells(lt.tumor[i]) }
        val vis=if(show||gifName!=null) DefaultVis(model,show,gifName,recordFreq,3) else null
        vis?.AddDraw("Scans",{0.0},{4.0},{v,min,max->BLACK},{ i,min,max->

            val red=if(middle!=null&&middle.tif[i]>0) 0.5 else 0.0
            val blue=if(end.tif[i]>0) 0.5 else 0.0
            val grey=if(model.tumor[i]>tumorSize) 0.5 else 0.0
            RGB(red+grey,grey,blue+grey)
            //if(model.tumor[i]>100000) WHITE
            //else if(day365.tif[i]>0) RED
            //else if(day731.tif[i]>0) BLUE
            //else BLACK

        })

        val tumorOutline=LayerFinder(model) {model.tumor[it]>tumorSize}
        val normalOutline=LayerFinder(model) {model.epi[it]>200000}
        val tumorMiddle=if(middle!=null)LayerFinder(model) {middle.tif[it]>0} else null
        val tumorEnd=LayerFinder(model) {end.tif[it]>0}
        vis?.AddDraw("tumorLay",{0.0},{19.0},{v,min,max->Util.CategorialColor(v.toInt()%20)},
                {i,min,max->Util.CategorialColor(tumorOutline[i]%20)},{tumorOutline.Update()})

        if(tumorMiddle!=null) {
            vis?.AddDraw("middle1Lay",{0.0},{((model.xDim+1)/2).toDouble()},{v,min,max-> Util.CategorialColor(v.toInt()%20)},
                    {i,min,max-> Util.CategorialColor(tumorMiddle!![i]%20)})
        }
        vis?.AddDraw("end2Lay",{0.0},{19.0},{v,min,max->Util.CategorialColor(v.toInt()%20)},
                {i,min,max->Util.CategorialColor(tumorEnd[i]%20)})
        var saver3D:Save3D?=null
        if(show) {
            saver3D=Save3D(model,1000,1000,gifName!!,{recordFreq>0&&it%recordFreq==0},null) {i,x,y,z->
                if(normalOutline[i]==1) {
                   RGBA(0.0,1.0,0.0,0.1)
                }
                else if(tumorMiddle!=null&&tumorMiddle[i]==1){
                    RGBA(1.0,0.0,0.0,0.05)
                }
                else if(tumorEnd[i]==1){
                    RGBA(0.0,0.0,1.0,0.05)
                }
                else if(model.tumor[i]>10000){
                    RGBA(1.0,1.0,1.0,1.0)
                }
                else RGBA(0.0,0.0,0.0,0.0)
//                    val pop=model.Total("tumor",i)
//                    val vegf=model.AvgVegf(i)*2+0.01
//                    val cons=model.AvgWar(i)*2+0.01
//                    val density=pop/(model.VOXEL_CAPACITY*1.0)
//                    //val color=HeatMapJet(cons/(cons+vegf),0.0,1.0)
//                    RGBA(cons/3+0.2,0.2,vegf/3+0.2,1.0)
//                } else if(layers1[i]==1) RGBA(1.0,1.0,1.0,0.1)
//                else if(layers2[i]==1) RGBA(0.0,1.0,0.0,0.05)
//                else RGBA(0.0,0.0,0.0,0.0)
            }
        }

        val rec=LineRecorderMod(model)
        val doubling=DoublingRecorder(model,100000,"tumor")
        model.Setup()
    SetTumorPhenoCont(model,consPheno,vegfPheno)
    if(moveRate!=null) model.ChangeParams(model.movement!!.iDScalar,P("tumor" to pow(10.0,moveRate)))
    if(divRate!=null) {
        model.ChangeParams(model.capGrowth!!.iGrowth,P("tumor" to pow(10.0,divRate)))
        model.ChangeParams(model.o2Growth!!.iMaxDivRate,P("tumor" to pow(10.0,divRate)))
    }
    model.InstantEndo()

//        model.ChangeParams(model.vegf!!.iProd,P("tumor" to vegfRate*ENDO_RATIO))
//        model.ChangeParams(model.o2Consumption!!.irate,P("tumor" to model.GLUC_CONSUMPTION*o2Consumption))
//        model.ChangeParams(model.o2Growth!!.iStartDiv,P("tumor" to minDivO2))
//        model.ChangeParams(model.o2Growth!!.iMaxDiv,P("tumor" to maxDivO2))

        var running=false
        tumorOutline?.Update()
        normalOutline?.Update()
        tumorMiddle?.Update()
        tumorEnd?.Update()
        saver3D?.GenFrame()
        saver3D?.GenFrame()
        vis?.ToPNG()
        var checkedYear1=false
        var checkedYear2=false
        while(model.tick<days) {
            model.Step()
            tumorOutline?.Update()
            normalOutline?.Update()
            if(yearSetting==0) {
                if(!checkedYear1&&GetTumorVol(model.tumor,tumorSize)>=middleVol!!) {
                    TumorVsDcmAnalysis(model,31,beginning,middle!!,tumorOutline!!,tumorMiddle!!,tumorSize,"Long1",rec)
                    if(recordFreq<0)
                        vis?.ToPNG()
                        saver3D?.GenFrame()
                        saver3D?.GenFrame()
                    checkedYear1=true
                }
            }
            else{
                if(!checkedYear1&&GetTumorVol(model.tumor,tumorSize)>=endVol){
                    if(yearSetting==1||yearSetting==2) {
                        TumorVsDcmAnalysis(model,31,beginning,end,tumorOutline,tumorEnd!!,tumorSize,"Short",rec)
                        if(recordFreq<0)
                            vis?.ToPNG()
                            saver3D?.GenFrame()
                            saver3D?.GenFrame()
                    }
                    checkedYear1=true
                }
            }
            if(yearSetting==0) {
                if(checkedYear1&&!checkedYear2&&GetTumorVol(model.tumor,tumorSize)>=endVol) {
                    TumorVsDcmAnalysis(model,31,beginning,end,tumorOutline!!,tumorEnd!!,tumorSize,"Long2",rec)
                    if(recordFreq<0)
                        vis?.ToPNG()
                        saver3D?.GenFrame()
                        saver3D?.GenFrame()
                    checkedYear2=true
                }
                if(checkedYear2) break
            }
            else{
                if(checkedYear1) break
            }
        }
//        if(!checkedYear1) {
//            TumorVsDcmAnalysis(model,beginning,day365,tumorOutline!!,tumorYear1!!,tumorSize,365,rec)
//        }
//        if(!checkedYear2) {
//            TumorVsDcmAnalysis(model,beginning,day731,tumorOutline!!,tumorYear2!!,tumorSize,731,rec)
//        }
        rec.Record("EndDay",model.tick.toDouble())
        doubling.RecordDoublingDays(rec)
        vis?.End()
        model.End()
        return rec
    }
}



//C:\\Users\Rafael\\Desktop\\Pythons\\_Thesis\\MultiSpeciesPhenoInit\\PhenosSepTest.csv
fun ExportModelView(inPath:String,outPaths:Array<String>){
    val f=FileIO(inPath,"r")
    val raw=f.ReadInts(",")[0]
    val win=OpenGL3DWindow(1000,1000,raw[0],raw[1],raw[2])
    win.AddLight(GreyScale(0.1),GreyScale(1.0),14.5,14.5,-2.0)
    var i=3
    var iOut=0
    while(raw.size>i){
        win.Clear(BLACK)
        val k=i+raw[i]*2
        i+=1
        while(i<k){
//            println(raw[i])
            win.VoxelLight(raw[i],raw[i+1])
            i+=2
        }
        i=k+4
        win.ShineLight(14.5,14.5,-2.0)
        win.Update()
        win.ToPNG(outPaths[iOut])
        iOut++
    }

}

fun CircularityTest(model:Grid3D,GetVol:(Int)->Boolean):Pair<Double,Double> {
    var vol=0.0
    val centerX=model.Xdim()/2
    val centerY=model.Ydim()/2
    val centerZ=model.Zdim()/2
    var maxRad=0.0
    model.IXYZiter{i,x,y,z->
        if(GetVol(i)) {
            vol++
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y+0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y+0.5,z-0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y-0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y-0.5,z-0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y+0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y+0.5,z-0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y-0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y-0.5,z-0.5))
        }
    }
    return Pair(maxRad/pow(vol,1.0/3),vol)
}
fun CircularityTest2(model:Grid3D,exp:Double,layers:LayerFinder,GetVol:(Int)->Boolean):Pair<Double,Double> {
    var vol=0.0
    val centerX=model.Xdim()/2
    val centerY=model.Ydim()/2
    val centerZ=model.Zdim()/2
    var radSum=0.0
    var numRads=0
    layers.Update()
    for(i in model.indices) if(GetVol(i)) vol++
    val volPow=pow(vol,1.0/3)
    model.IXYZiter {i,x,y,z->
        if(layers[i]==1){
            var maxRad=0.0
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y+0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y+0.5,z-0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y-0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y-0.5,z-0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y+0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y+0.5,z-0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y-0.5,z+0.5))
            maxRad=max(maxRad,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y-0.5,z-0.5))
            radSum+=pow(maxRad/volPow,exp)
            numRads++
        }
    }
    return Pair(radSum/numRads,vol)
}


open class ABM_PDE(sideLen:Int,moveRate:Double,viscosity:Double,prolifRate:Double,initPop:Int,show:Boolean,saveFreq:Int,recFreq:Int,visScale:Int,gifName:String?):NSCLC(sideLen,sideLen,sideLen,mmScaleFactor=1.0) {
    val hoodLen=18
    val cells=this.GenPopGrid(listOf("cells","any"),hoodLen)
    val capCalc=CapacityCalc(this,VOXEL_CAPACITY,2.0)
    val growth=LogisticGrowth(this,P("cells" to prolifRate),capCalc)
    //var deathRates:RandomDeath?=null
    val movement=DensityFunctionMoveHeterogenous2(this,P("cells" to moveRate),viscosity){pow(1.0-it,2.0)}
    val vis=if(show||gifName!=null)Vis2D(this,intArrayOf(7,14,21),visScale,show,gifName,saveFreq,false) else null
    val rec=if(recFreq>0)LineRecorderMod(this)else null
    //val layers=TumorLayerFinder(this,"cells")
    var vol=0.0
    init{
        InitCells(this,cells){i,x,y,z->
            if(i==I(xDim/2,yDim/2,zDim/2))initPop
            else 0
        }
        vis?.AddDraw("cells",{0.0},{VOXEL_CAPACITY},{v,min,max->HeatMapParula(v,min,max)},{i,min,max->CustHeatMap(cells.Get(i).toDouble(),min,max)})
        rec?.AddRecording("RV_Ratio",{it%recFreq==0}){
            //val (circ,volume)=CircularityTest2(this,2.0,layers){i->cells[i]>0}
            val (circ,volume)=CircularityTest(this){i->cells[i]>0}
            vol=volume
            circ
        }
    }
    fun Run(steps:Int,stopVol:Double){
        Setup(0)
        for(i in 0 until steps){
            Step()
            vis?.Draw()
            if(vol/length>=stopVol)break
        }
        rec?.Record("finalDay",tick.toDouble())
        End()
    }
}

fun TissueCalibrationTest(density:Double){
    val model=MinimalModel(GenGrid3Ddouble(10,10,10){i->density},1.0)
    model.AddBaseParams()
    model.Setup(10)
    for(i in 0 until 100000){
        println("epi:${model.epi.Pop().toDouble()/(model.length*model.VOXEL_CAPACITY)} endo:${model.endo.Pop().toDouble()/(model.length*model.ENDO_CAPACITY)} o2:${model.o2.GetAvg()}")
        model.Step()
    }
//    print("${model.epi.Pop()/(model.length*model.VOXEL_CAPACITY)},")
}




//

fun main() {
//    val data=LoadLungDcmTif("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\101192_0.dat")
//    val data2=LoadLungDcmTif("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\101192_365.dat")
//    val data3=LoadLungDcmTif("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\101192_731.dat")
//    val surrounding=GetMedianDensityAroundTumor(data)
//    val inside=GetMeanDensityInsideTumor(data)
//    val lt=SeparateTumorLungProp(data,(inside-surrounding)/inside)
//    TissueCalibrationTest(0.4)
//    ExportModelView("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\MultiSpeciesPhenoInit\\PhenosSepTest.csv",arrayOf("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\test1.png","C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\test2.png","C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\test3.png"))
//    DispTissue("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\StackedSpecies\\ScaledLung.csv",32,0,53)
//    DispTissue("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\StackedSpecies\\ScaledLung.csv",25,0,50)
    val runner=Runner()
//    runner.SingleSpeciesPatientGA("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\120070_2",)
//    runner.SingleSpeciesPatientGA("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\105771_0",2,1000,730,4.0,1.0,-1.25,-4.0,"SupplementPatientA",5)
//    runner.SingleSpeciesPatientGA("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\205900_2",1,1000,730,2.0,1.0,-1.25,-3.0,"SupplementPatientD",1)
//    runner.SingleSpeciesPatientGA("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\120070_2",1,1000,730,3.0,1.0,-1.5,-3.5,"SupplementPatientA",5)
//    runner.SingleSpeciesPatientGA("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\RawData\\HalTumors\\217203_0",2,1000,730,4.0,0.0,-1.5,-3.0,"SupplementPatientB",5)
//    runner.PhenoInitLung("C:\\Users\\Rafael\\Desktop\\Pythons\\_Thesis\\MultiSpeciesManyStartPoints\\ScaledLung.csv",28,0,53,15,6,15,0.001,0,0,1000,1000000,13500,5,"SupplementHighStart",true);
//    runner.MultiSpeciesExpt(5,2.0,1E-3,0.1,10,10000,13500,20,"SupplementLowEvo",true,true,false)
//    runner.MultiSpeciesExpt(5,2.0,1E-3,0.9,10,10000,13500,20,"SupplementHighEvo",true,true,false)
//    runner.SimpleTestModel(1E-5,1.0,4.0,1000,300,"test",10,true)
//    runner.SingleSpeciesDoublingTime(0.1,4,0,1000,100000,13500,20,"SupplementLowAngio",true,true)
//    runner.SingleSpeciesDoublingTime(0.1,0,4,1000,100000,13500,20,"SupplementLowCons",true,true)
//    runner.SingleSpeciesDoublingTime(0.9,4,0,1000,100000,13500,20,"SupplementHighAngio",true,true)
//    runner.SingleSpeciesDoublingTime(0.9,0,4,1000,100000,13500,20,"SupplementHighCons",true,true)
    runner.MultiSpeciesExpt(5,2.0,1e-2,0.1,1000,100000,13500,20,"test",true,true,false)
//    GatewayServer(runner).start(); println("running")
}
