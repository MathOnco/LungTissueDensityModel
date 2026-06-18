package _Raf._Thesis.Models

import HAL.GridsAndAgents.Grid3Ddouble
import HAL.Util
import _Raf._Thesis.*
import _Raf._Thesis.DiffMods.DiffProductionCapped
import _Raf._Thesis.DiffMods.Diffusion
import _Raf._Thesis.DiffMods.MichaelisMentenConsumption
import _Raf._Thesis.DivDeathMods.ConditionalCapacityLogistic
import _Raf._Thesis.DivDeathMods.RandomDeath
import _Raf._Thesis.DivDeathMods.ResourceBasedDivDeath
import _Raf._Thesis.GeneralMods.PDEGradientTracker
import _Raf._Thesis.GeneralMods.PopGradientTracker
import _Raf._Thesis.InitMods.InitCellClump
import _Raf._Thesis.InitMods.InitCells
import _Raf._Thesis.InitMods.InitCellsWithGap
import _Raf._Thesis.InteractionMods.DensityDepKill
//import _Raf._Thesis.MovementMods.DFunctionMove
import _Raf._Thesis.TissueMods.EndoCapAvgShift
import _Raf._Thesis.TissueMods.VegfCapShift
import _Raf._Thesis.VisAndDataMods.DataRecorder
import _Raf._Thesis.VisAndDataMods.Vis2D
import kotlin.math.abs
import kotlin.math.max

    fun MoveModelHelper(sideLen:Int,nDays:Int,steadyStateO2:Double,tumorStartDivO2:Double,maxMove:Double,moveFrac:Double,show:Boolean,recordFreq:Int,hood:Int,name:String,x:Int=-1,y:Int=-1,z:Int=-1):DataRecorder {
        val hoodLen=arrayOf(26,18,6)
        val model=NSCLC(sideLen,sideLen,sideLen)
        val lung=LoadPartLungScaled("/Users/rafaelbravo/Desktop/Pythons/LIDC/lung3.csv",2.5,sideLen,sideLen,sideLen,3,model.rng,x,y,z)
        val endoCaps=Grid3Ddouble(lung.xDim,lung.yDim,lung.zDim)

//        val tumor=model.GenPopGrid(listOf("tumor","epi","abnormal","live","any")){vnHood}
//        val epi=model.GenPopGrid(listOf("epi","normal","tissue","live","any")){vnHood}
//        val endo=model.GenPopGrid(listOf("endo","tissue","normal","live","any")){vnHood}
        val tumor=model.GenPopGrid(listOf("tumor","epi","abnormal","live","any"),hoodLen[hood])
        val epi=model.GenPopGrid(listOf("epi","normal","tissue","live","any"),hoodLen[hood])
        val endo=model.GenPopGrid(listOf("endo","tissue","normal","live","any"),hoodLen[hood])
//        val tumor=model.GenPopGrid(listOf("tumor","epi","abnormal","live","any")){if(model.ItoZ(it)%2==0)evenHood else oddHood}
//        val epi=model.GenPopGrid(listOf("epi","normal","tissue","live","any")){if(model.ItoZ(it)%2==0)evenHood else oddHood}
//        val endo=model.GenPopGrid(listOf("endo","tissue","normal","live","any")){if(model.ItoZ(it)%2==0)evenHood else oddHood}
        val o2=model.GenPDEGrid(listOf("o2","body","any"),100,0.0001,0.5)

        //initial condition
        if(steadyStateO2<0) {
            endoCaps.Iter {endoCaps.Set(it,lung.Get(it)*model.ENDO_CAPACITY)}
            InitCells(model,epi) {i,x,y,z->(lung.Get(i)*(model.VOXEL_CAPACITY-model.ENDO_CAPACITY)).toInt()}
            InitCells(model,endo) {i,x,y,z->GetLocalSteadyStatePop(DEATH_RATE,0.1,endoCaps.Get(i)).toInt()}
        }
        else{
            endoCaps.Iter {endoCaps.Set(it,steadyStateO2*model.ENDO_CAPACITY)}
            InitCells(model,epi) {i,x,y,z->(steadyStateO2*(model.VOXEL_CAPACITY-model.ENDO_CAPACITY)).toInt()}
            InitCells(model,endo) {i,x,y,z->GetLocalSteadyStatePop(DEATH_RATE,0.1,endoCaps.Get(i)).toInt()}
        }
        InitCellClump(model,0.0,tumor) {dist, ct ->  10}
        //VegFcapShift(model,endoCaps,STROMA_CAPACITY,Params("tumor" to 1.0,"any" to 0.0))
        VegfCapShift(model,endoCaps,model.VOXEL_CAPACITY, model.ENDO_CAPACITY,P("tumor" to 1.0,"any" to 0.0))

        //Cell Rules
        RandomDeath(model,deathRates=P("any" to DEATH_RATE))
        ResourceBasedDivDeath(model,o2,
                startDie=P("epi" to 0.0,"any" to -1.0),
                mustDie=P("any" to 0.0),
                startDiv=P("tumor" to tumorStartDivO2,"any" to 0.5),
                maxDiv=P("any" to 0.8),
                maxDivRate=P("any" to 0.15))
        ConditionalCapacityLogistic(model,
                growthRates=P("endo" to 0.1,"any" to -1.0),
                capacityProps=P("any" to 1.0),totalType="endo",refreshDaily=true) {endoCaps.Get(it)}
        //EndoCapAvgShift(model,endoCaps,endo,DEATH_RATE,0.1,0.5)

//        DFunctionMove(model,dScalar=Params("any" to maxMove)) {moveFrac/(moveFrac+model.Total("any")[it])}//pow(model.Total("any")[it].toDouble(),1.5))}

        //PDE
        DiffProductionCapped(model,o2,power=1.0) {endo.Get(it)*1.7e-6*(DIFF_STEP)}
        Diffusion(model,rates=P("any" to 1.82e-3*DIFF_STEP))
        MichaelisMentenConsumption(model,o2,0.5,maxRates=P("endo" to -1.0,"any" to 4.5e-8*DIFF_STEP))

        //draw
        var vis:Vis2D?=null
        if(show||recordFreq>0) {
            vis=Vis2D(model,intArrayOf(sideLen*1/8,sideLen*2/8,sideLen*3/8,sideLen*4/8,sideLen*5/8,sideLen*6/8,sideLen*7/8),5,show,name,recordFreq)
            vis.AddDraw("Tumor",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max-> if(tumor.Get(i)==0) Util.BLACK else Util.HeatMapJet(tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)})
            vis.AddDraw("epi",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max-> if(epi.Get(i)==0) Util.BLACK else Util.HeatMapJet(epi.Get(i).toDouble(),min,max)})
            vis.AddDraw("endo",{1.0},{model.ENDO_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max-> if(endo.Get(i)==0) Util.BLACK else Util.HeatMapJet(endo.Get(i).toDouble(),min,max)})
            vis.AddDraw("O2",{0.0},{1.0},Util::HeatMapRGB, {i,min,max-> Util.HeatMapRGB(o2.Get(i),min,max)})
            vis.AddDraw("TumorWGrey",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max->
                if(tumor.Get(i)==0) Util.GreyScale(model.Total("any",i)*1.0/max)
                else Util.HeatMapJet(tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)
            })
            vis.AddDraw("GreyScale",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
        }

        //recording
        val rec=DataRecorder(model)
        rec.AddRecording("TumorPop") { tumor.Pop().toDouble() }
        rec.AddRecording("TumorAvgDist") { tumor.fold(0.0){acc, i -> acc+(tumor.Get(i)*CenterDist(model,i))/tumor.Pop() } }
        rec.AddRecording("TumorMaxDist") { tumor.fold(0.0){acc,i-> max(CenterDist(model,i),acc)} }
        val startTime=System.nanoTime()
        rec.AddRecording("ProgramTime"){(System.nanoTime()-startTime).toDouble()}

        //main model
        model.Setup(10)
        for(i in 0 until nDays) model.Step()
        rec.RecordStep()
        vis?.ToPNG()
        model.End()
        return rec
    }

    fun NecrosisModelHelper(sideLen:Int,nDays:Int,show:Boolean,recordFreq:Int,name:String,x:Int=-1,y:Int=-1,z:Int=-1):DataRecorder {
        //initial resources
        val mooreHoodLen=26
        val model=NSCLC(sideLen,sideLen,sideLen)
        val lung=LoadPartLungScaled("/Users/rafaelbravo/Desktop/Pythons/LIDC/lung3.csv",2.5,sideLen,sideLen,sideLen,3,model.rng,x,y,z)
        val endoCaps=Grid3Ddouble(lung.xDim,lung.yDim,lung.zDim)
        endoCaps.Iter {endoCaps.Set(it,lung.Get(it)*model.ENDO_CAPACITY)}

        val tumor=model.GenPopGrid(listOf("tumor","epi","abnormal","live","any"),mooreHoodLen)
//        val necro=model.GenPopGrid(listOf("necro","abnormal","any"))
        val epi=model.GenPopGrid(listOf("epi","normal","tissue","live","any"),mooreHoodLen)
        val endo=model.GenPopGrid(listOf("endo","tissue","normal","live","any"),mooreHoodLen)
//        val m2macro=model.GenPopGrid(listOf("m2macro","macro","immune","normal","live","any"))

        val o2=model.GenPDEGrid(listOf("o2","body","any"),100,0.0001,0.5)
        val cytokine=model.GenPDEGrid(listOf("cytokine","body","any"),100,0.001,0.0)
//        val CYTOKINE_PRODUCTION=0.3;val CYTOKINE_DECAY=0.95
//        cytokine.AddStepFn {
//            for(i in 0 until cytokine.length) {
//                cytokine.Scale(i,CYTOKINE_DECAY)
//                val macronecro=m2macro.Get(i)*necro.Get(i)
//                if(macronecro>0) {
//                    cytokine.Add(i,(macronecro*CYTOKINE_PRODUCTION)/model.Total("any",i))
//                }
//            }
//        }
        val totalGrads=PopGradientTracker(model,"any")
        val cytokineGrads=PDEGradientTracker(model,cytokine)

        //initial condition
        InitCellClump(model,0.0,tumor) {dist, ct ->  1000}
//        HomogenousInitCells(model,epi) {(lung.Get(it)*(STROMA_CAPACITY-ENDO_CAPACITY)).toInt()}
//        HomogenousInitCells(model,endo) {GetLocalSteadyStatePop(DEATH_RATE,0.1,endoCaps.Get(it)).toInt()}
        InitCellsWithGap(model,epi,10.0) {(lung.Get(it)*(model.VOXEL_CAPACITY-model.ENDO_CAPACITY)).toInt()}
        InitCellsWithGap(model,endo,10.0) {GetLocalSteadyStatePop(DEATH_RATE,0.1,endoCaps.Get(it)).toInt()}
        val M2_STEADY_STATE=100000
//        ScatterCells(model,m2macro){if(m2macro.Pop()<M2_STEADY_STATE) (M2_STEADY_STATE-m2macro.Pop()).toInt() else 0}

        //proliferation and death
        val CLOT_DENSITY=1000
//        SpontaneousGeneration(model,necro) {
//            if(model.Total("tissue",it)==0&&endoCaps[it]>0) CLOT_DENSITY-necro.Get(it) else 0
//        }
        RandomDeath(model,deathRates=P("necro" to DEATH_RATE/10,"m2macro" to DEATH_RATE/10,"any" to DEATH_RATE))
        val O2_NECRO_CONC=0.2
//        TransitionCalcProb(model,"epi",necro) {i->
//            val o=max(o2.Get(i),0.0)
//            if(o<O2_NECRO_CONC) 0.3*((O2_NECRO_CONC-o)/O2_NECRO_CONC) else 0.0
//        }
        ResourceBasedDivDeath(model,o2,
                startDie=P("epi" to 0.0,"any" to -1.0),
                mustDie=P("any" to 0.0),
                startDiv=P("tumor" to 0.2,"any" to 0.5),
                maxDiv=P("any" to 0.8),
                maxDivRate=P("any" to 0.15))
        ConditionalCapacityLogistic(model,
                growthRates=P("endo" to 0.1,"any" to -1.0),
                capacityProps=P("any" to 1.0),totalType="endo",refreshDaily=true) {endoCaps.Get(it)}
        EndoCapAvgShift(model,endoCaps,endo,DEATH_RATE,0.1,0.5)

        //movement
//        Chemotaxis(model,cytokineGrads,"normal",
//                scalingFactor=Params("tissue" to 1.0,"immune" to 10.0,"any" to 0.0),
//                maxVel=Params("tissue" to 0.01,"immune" to 0.1,"any" to 0.0))
        //moveRates = Params("any" to 0.001),capacity = STROMA_CAPACITY,minimum = 0.000001)
//        DFunctionMove(model,dScalar=Params("any" to 0.05)) {1000.0/(1000+model.Total("any")[it])}//pow(model.Total("any")[it].toDouble(),1.5))}
//        CellPressureMovement(model,totalGrads.gradients,0.05,370000.0,
//                randomMoveProb=Params("any" to 0.00001,"m2macro" to 0.05),
//                pressureSlope=Params("tumor" to 0.035,"any" to -1.0),pressureMin=0.000001)
//        CellPressureMovement(model,totalGrads.gradients,0.05,370000.0,
//                randomMoveProb=Params("any" to 0.00001,"m2macro" to 0.05),
//                pressureSlope=Params("tumor" to 0.035,"any" to -1.0),pressureMin=0.000)

        //interaction
        //DensityDepKill(model,"abnormal","endo"){0.05}
        DensityDepKill(model,"abnormal","endo") {0.08}
//        DensityDepKill(model,"m2macro","necro") {1.0}
//        DensityDepKill(model,"epi","necro"){0.1}

        //PDE
        DiffProductionCapped(model,o2,power=1.0) {endo.Get(it)*1.7e-6*(DIFF_STEP)}
        Diffusion(model,rates=P("any" to 1.82e-3*DIFF_STEP))
        MichaelisMentenConsumption(model,o2,0.5,maxRates=P("endo" to -1.0,"any" to 4.5e-8*DIFF_STEP))

        //draw
        val vis=Vis2D(model,intArrayOf(sideLen*1/8,sideLen*2/8,sideLen*3/8,sideLen*4/8,sideLen*5/8,sideLen*6/8,sideLen*7/8),5,show,name,recordFreq)
        vis.AddDraw("Tumor",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max-> if(tumor.Get(i)==0) Util.BLACK else Util.HeatMapJet(tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)})
        vis.AddDraw("epi",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max-> if(epi.Get(i)==0) Util.BLACK else Util.HeatMapJet(epi.Get(i).toDouble(),min,max)})
        vis.AddDraw("endo",{1.0},{model.ENDO_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max-> if(endo.Get(i)==0) Util.BLACK else Util.HeatMapJet(endo.Get(i).toDouble(),min,max)})
//        vis.AddDraw("necro",1.0,CLOT_DENSITY.toDouble(),{v,min,max-> HeatMapJet(v,min,max)}) {i,min,max-> if(necro.Get(i)==0) BLACK else HeatMapJet(necro.Get(i).toDouble(),min,max)}
//        vis.AddDraw("m2macro",1.0,100.0,{v,min,max-> HeatMapJet(v,min,max)}) {i,min,max-> if(m2macro.Get(i)==0) BLACK else HeatMapJet(m2macro.Get(i).toDouble(),min,max)}
        vis.AddDraw("O2",{0.0},{1.0},Util::HeatMapRGB, {i,min,max-> Util.HeatMapRGB(o2.Get(i),min,max)})
//        vis.AddDraw("cytokine",0.0,1.0,:HeatMapRGB) {i,min,max-> HeatMapRGB(cytokine.Get(i),min,max)}
//        vis.AddDraw("Epi Diff",-5000.0,5000.0,{v,min,max-> if(v<0) RGB(v/min,0.0,0.0) else RGB(0.0,v/max,0.0)}) {i,min,max->
//            val dif=model.Total("any",i)-lung.Get(i)*STROMA_CAPACITY
//            if(dif<0) RGB(dif/min,0.0,0.0) else RGB(0.0,dif/max,0.0)
//        }
        vis.AddDraw("TumorWGrey",{1.0},{model.VOXEL_CAPACITY},{v,min,max-> Util.HeatMapJet(v,min,max)}, {i,min,max->
            if(tumor.Get(i)==0) Util.GreyScale(model.Total("any",i)*1.0/max)
            else Util.HeatMapJet(tumor.Get(i).toDouble(),0.0,model.VOXEL_CAPACITY)
        })
        vis.AddDraw("GreyScale",{0.0},{model.VOXEL_CAPACITY},{i,min,max-> Util.GreyScale(i,min,max)}, {i,min,max-> Util.GreyScale(model.Total("any",i)*1.0/max)})
//        vis.AddDraw("CT Image",0.0,1.0,{i,min,max-> GreyScale(i,min,max)}) {i,min,max-> GreyScale(lung.Get(i))}

        //recording
        val rec=DataRecorder(model)
        rec.AddRecording("StromaDif") {
            var acc=0.0
            for(i in 0 until epi.length) acc+=abs(lung.Get(i)*30000-model.Total("any",i))
            acc
        }

        //main model
        model.Setup(10)
        for(i in 0 until nDays) {
            model.Step()
        }
        rec.RecordStep()
        vis.ToPNG()
        model.End()
        return rec
    }

