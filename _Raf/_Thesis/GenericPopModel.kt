package _Raf._Thesis

import DIV_DIE
import HAL.GridsAndAgents.*
import HAL.Interfaces.Grid2D
import HAL.Interfaces.Grid3D
import HAL.Tools.Modularity.ModuleSetManager
import HAL.Tools.Modularity.VarSetManager
import HAL.Tools.MultinomialCalc
import MapTypes
import Mod
import PDE
import PDESet
import PopGrid
import TRANS
import TotalCt
import java.lang.IllegalArgumentException
import java.lang.IllegalStateException
import java.util.ArrayList
inline fun Grid2D.XYiter(Action:(x:Int,y:Int)->Unit):Grid2D {
    for(x in 0 until Xdim()){
        for(y in 0 until Ydim()) {
            Action(x,y)
        }
    }
    return this
}

inline fun Grid3D.XYZiter(Action:(x:Int,y:Int,z:Int)->Unit) {
    for(x in 0 until Xdim()){
        for(y in 0 until Ydim()) {
            for(z in 0 until Zdim()) {
                Action(x,y,z)
            }
        }
    }
}
inline fun Grid3D.IXYZiter(Action:(i:Int,x:Int,y:Int,z:Int)->Unit) {
    var i=0
    for(x in 0 until Xdim()){
        for(y in 0 until Ydim()) {
            for(z in 0 until Zdim()) {
                Action(i,x,y,z)
                i++
            }
        }
    }
}

inline fun Grid3D.Iter(Action:(i:Int)->Unit) {
    for(i in indices) Action(i)
}
operator fun Grid3Dint.get(i:Int):Int {
    return Get(i)
}
operator fun Grid3Dint.set(i:Int,v:Int) {
    Set(i,v)
}
operator fun Grid3Dlong.get(i:Int):Long {
    return Get(i)
}
operator fun Grid3Dlong.set(i:Int,v:Long) {
    Set(i,v)
}
operator fun Grid3Ddouble.get(i:Int):Double {
    return Get(i)
}
operator fun Grid3Ddouble.set(i:Int,v:Double) {
    Set(i,v)
}

operator fun PopulationGrid3D.get(i:Int): Int {
    return Get(i)
}

var Grid3D.indices:IntRange
    get()=0 until this.Length()
    set(value) {}

inline fun GenGrid3Ddouble(x:Int,y:Int,z:Int,Init:(i:Int)->Double):Grid3Ddouble {
    val ret=Grid3Ddouble(x,y,z)
    for(i in ret.indices)ret[i]=Init(i)
    return ret
}
inline fun GenGrid3Ddouble(x:Int,y:Int,z:Int,Init:(x:Int,y:Int,z:Int)->Double):Grid3Ddouble {
    val ret=Grid3Ddouble(x,y,z)
    ret.XYZiter{x2,y2,z2->ret.Set(x2,y2,z2,Init(x2,y2,z2))}
    return ret
}
inline fun GenGrid3Dint(x:Int,y:Int,z:Int,Init:(i:Int)->Int):Grid3Dint {
    val ret=Grid3Dint(x,y,z)
    for(i in ret.indices)ret[i]=Init(i)
    return ret
}
inline fun GenGrid3Dint(x:Int,y:Int,z:Int,Init:(x:Int,y:Int,z:Int)->Int):Grid3Dint {
    val ret=Grid3Dint(x,y,z)
    ret.XYZiter{x2,y2,z2->ret.Set(x2,y2,z2,Init(x2,y2,z2))}
    return ret
}

typealias P=HashMap<String,Double>

private operator fun PopulationGrid1DLong.get(i:Int):Long {
    return this.Get(i)
}


open class NSCLCMod(val G:NSCLC):Mod(){
    init{
        if(G.__stage>1)throw IllegalStateException("Can't add mod after Setup!")
        G.mods.AddModule(this)
    }
}

open class GenericPopModel(val xDim:Int,val yDim:Int,val zDim:Int,val mooreProb:Double):Grid3D {
    var tick=0
    var __stage=0
    val length=xDim*yDim*zDim
    val mods=ModuleSetManager<Mod>(Mod::class.java)
    val popVars=VarSetManager()
    val pdeVars=VarSetManager()
    val pops=arrayListOf<PopGrid>()
    val popLists=HashMap<String,ArrayList<PopGrid>>()
    val totals=HashMap<String,TotalCt>()
    val pdes=arrayListOf<PDE>()
    val pdeSets=arrayListOf<PDESet>()
    internal val varRequests=ArrayList<Pair<Int,P>>()
    internal val pdeVarRequests=ArrayList<Pair<Int,P>>()
    val mooreVoxs=(length*mooreProb).toInt()
    private val mooreList=IntArray(length){it}
    override fun Xdim() = xDim
    override fun Ydim() = yDim
    override fun Zdim() = zDim
    override fun Length() = length
    override fun IsWrapX() = false
    override fun IsWrapY() = false
    override fun IsWrapZ() = false
    fun GenPopGrid(types:List<String>,hoodLen:Int):PopGrid {
        if(__stage!=0) throw IllegalStateException("Must create all Pops and PDEs before adding Mods or starting Totals")
        val grid=PopGrid(xDim,yDim,zDim,types,this,hoodLen)
        pops.add(grid)
        for(type in types) {
            if(!popLists.containsKey(type)){
                popLists[type]=arrayListOf(grid)
            }
            else{
                popLists[type]!!.add(grid)
            }
        }
        return grid
    }

    fun UpdateCt():Int {
        return pops[0].UpdateCt()
    }

    fun ChangeParams(iParam:Int,values:P){
        if(__stage<2) throw IllegalStateException("Must call Setup before changing params!")
        MapPopTypesIncomplete(iParam,values)
    }
    fun ChangePDEParams(iParam:Int,values:P){
        if(__stage<2) throw IllegalStateException("Must call Setup before changing params!")
        MapPDETypesIncomplete(iParam,values)
    }

    fun GetPopGrid(id:String):PopGrid {
        val pops=popLists[id]
        if(pops!!.size>1){
            throw IllegalArgumentException("id in GetPop call is not unique $id")
        }
        return pops!![0]
    }

    fun TotalPop(type:String):Long=popLists[type]!!.fold(0L){acc,pop->acc+pop.Pop()}

    fun Total(type:String):TotalCt {
        if(__stage==0) __stage=1
        if(!totals.contains(type)) {
            totals[type]=TotalCt(popLists[type]!!)
        }
        return totals[type]!!
    }

    fun Total(type:String,i:Int):Int {
        if(__stage==0) __stage=1
        if(!totals.contains(type)) {
            totals[type]=TotalCt(popLists[type]!!)
        }
        return totals[type]!![i]
    }

    //TODO: IMPELEMENT TOTAL WITH FUNCTION AND LABEL TO TRACK, ADDTOTAL AND TOTAL!!!

    fun UpdateStart(){
        for(pop in pops) pop.Update()
        for(pdes in pdeSets) pdes.Step()
    }

//    fun ResetAllFields(){
//        for(pop in pops) {
//            pop.ResetFields()
//        }
//
//    }
    fun ResetAllTransitions(){
        for(pop in pops) {
            pop.ResetTransitions()
        }
    }
    fun ResetAllMoves(){
        for(pop in pops) {
            pop.ResetMoves()
        }

    }

    fun AddPDEParam(mapping:P):Int{
        if(__stage==2) throw IllegalStateException("Can't add PDE Params after running Setup")
        val i=pdeVars.NewVar()
        pdeVarRequests.add(i to mapping)
        return i
    }

    fun AddParam(mapping:P):Int{
        if(__stage==2) throw IllegalStateException("Can't add PDE Params after running Setup")
        val i=popVars.NewVar()
        varRequests.add(i to mapping)
        return i
    }


//    fun GenPDESet(maxSteps:Int,names:List<String>?,maxDeltas:List<Double>?):PDESet{
//        val pde=PDESet(this,maxSteps,names,maxDeltas)
//        pdes.add(pde)
//        return pde
//    }
    fun GenPDEGrid(types:List<String>,inSet:PDE,maxDelta:Double=-1.0,initalValue:Double=0.0):PDE {
    if(__stage!=0) throw IllegalStateException("Must create all Pops and PDEs before adding Mods or starting Totals")
    val grid=PDE(xDim,yDim,zDim,types,inSet,maxDelta,this)
        if(initalValue!=0.0){
            grid.SetAll(initalValue)
            grid.Update()
        }
        pdes.add(grid)
        return grid
    }
    fun GenPDEGrid(types:List<String>,maxSteps:Int,maxDelta:Double=-1.0,initalValue:Double=0.0):PDE {
        if(__stage!=0) throw IllegalStateException("Must create all Pops and PDEs before adding Mods or starting Totals")
        val grid=PDE(xDim,yDim,zDim,types,maxSteps,maxDelta,this)
        if(initalValue!=0.0){
            grid.SetAll(initalValue)
            grid.Update()
        }
        pdes.add(grid)
        pdeSets.add(grid.mySet)
        return grid
    }


    open fun Setup(pdeSteps:Int=0){
        pops.forEachIndexed {i,pop->
            popVars.AddVarSet(pop)
            pop.id=i
            pop.transitionProbs=Array(pops.size){if(it==pop.id) DoubleArray(length) else null}
        }
        for (pde in pdes) pdeVars.AddVarSet(pde)
        for((i,params) in varRequests) MapPopTypes(i,params)
        for((i,params) in pdeVarRequests) MapPDETypes(i,params)

        mods.Iter("Init").forEach {
            it.Init()
        }
        UpdateStart()
        __stage=2
        if(pdeSteps!=0){
            InitPDEs(pdeSteps)
        }

    }

    fun InitPDEs(pdeSteps:Int){
        for(i in 0 until pdeSteps) {
            for(pde in pdeSets) {
                pde.Step()
            }
        }
    }

    fun End(){
        mods.Iter("End").forEach { it.End() }
    }

    fun MapPopTypes(index:Int,mapping:P) {
        try {
            for(pop in pops) pop.GetVars()!![index]=MapTypes(pop.types,mapping)!!
        }
        catch(e:Exception){
            println("Map Pop Types failed: keys:${mapping.keys} values:${mapping.values}")
            e.printStackTrace()
            System.exit(1)
        }
    }

    fun MapPDETypesIncomplete(index:Int,mapping:P){
        for(pde in pdes){
            val mapped=MapTypes(pde.types,mapping,false)
            if(mapped!=null) pde.GetVars()!![index]=mapped
        }
    }

    fun MapPopTypesIncomplete(index:Int,mapping:P){
        for(pop in pops){
            val mapped=MapTypes(pop.types,mapping,false)
            if(mapped!=null) pop.GetVars()!![index]=mapped

        }

    }

    fun MapPDETypes(index:Int,mapping:HashMap<String,Double>) {
        for(pde in pdes) pde.GetVars()!![index]=MapTypes(pde.types,mapping)!!
    }

    inline fun ForType(type:String,Behavior:(p:PopGrid)->Unit) {
        for(p in popLists[type]!!) Behavior(p)
    }

    inline fun ForIinType(type:String,Behavior:(p:PopGrid,i:Int) -> Unit){
        for(p in popLists[type]!!){
            for(i in p){
                Behavior(p,i)
            }
        }
    }

    inline fun ForTypeCount(type:String,Behavior:(p:PopGrid,ct:Int)->Unit) {
        val ct=popLists[type]!!.size
        for(p in popLists[type]!!) Behavior(p,ct)
    }
    inline fun ForPops(Behavior:(p:PopGrid) -> Unit){
        for(p in pops) Behavior(p)
    }

    fun Step(mn:MultinomialCalc){
        assert(__stage==2)
        ResetAllTransitions()
        mods.Iter("StepPre").forEach{it.StepPre()}
        mods.Iter("StepMove").forEach{it.StepMove()}
        for(pop in pops) {
            pop.StepMoves(mn)
            pop.state=DIV_DIE
        }
        for(pop in pops) pop.Update()
        ResetAllMoves()
        mods.Iter("StepDivDie").forEach { it.StepDivDie() }
        for(pop in pops){ pop.state=TRANS
        }
        mods.Iter("StepTrans").forEach{it.StepTrans() }
        for(pop in pops){
            pop.StepDivDieTrans(mn,pops)
        }
        for(pop in pops) pop.Update()
        //mods.Iter("StepPDE").forEach{it.StepPDE()}
        for(pde in pdeSets){
            pde.Step()
        }
        tick++
        mods.Iter("StepPost").forEach{it.StepPost()}
    }
    inline fun WriteMoveScratch6Old(scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double) {
        IXYZiter { i, x, y, z ->
            scratch[i * 6] = if (x + 1 < xDim) MoveCalc(i, I(x + 1, y, z)) else 0.0
            scratch[i * 6 + 1] = if (x - 1 > 0) MoveCalc(i, I(x - 1, y, z)) else 0.0
            scratch[i * 6 + 2] = if (y + 1 < yDim) MoveCalc(i, I(x, y + 1, z)) else 0.0
            scratch[i * 6 + 3] = if (y - 1 > 0) MoveCalc(i, I(x, y - 1, z)) else 0.0
            scratch[i * 6 + 4] = if (z + 1 < zDim) MoveCalc(i, I(x, y, z + 1)) else 0.0
            scratch[i * 6 + 5] = if (z - 1 > 0) MoveCalc(i, I(x, y, z - 1)) else 0.0
        }
    }
    inline fun WriteMoveScratch8Old(scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double) {
        IXYZiter { i, x, y, z ->
            scratch[i * 8] = if (x+1<xDim&&y+1<yDim&&z+1<zDim) MoveCalc(i, I(x + 1, y+1, z+1)) else 0.0
            scratch[i * 8+1] = if (x+1<xDim&&y+1<yDim&&z-1>0) MoveCalc(i, I(x + 1, y+1, z-1)) else 0.0
            scratch[i * 8+2] = if (x+1<xDim&&y-1>0&&z+1<zDim) MoveCalc(i, I(x + 1, y-1, z+1)) else 0.0
            scratch[i * 8+3] = if (x+1<xDim&&y-1>0&&z-1>0) MoveCalc(i, I(x + 1, y-1, z-1)) else 0.0
            scratch[i * 8+4] = if (x-1>0&&y+1<yDim&&z+1<zDim) MoveCalc(i, I(x - 1, y+1, z+1)) else 0.0
            scratch[i * 8+5] = if (x-1>0&&y+1<yDim&&z-1>0) MoveCalc(i, I(x - 1, y+1, z-1)) else 0.0
            scratch[i * 8+6] = if (x-1>0&&y-1>0&&z+1<zDim) MoveCalc(i, I(x - 1, y-1, z+1)) else 0.0
            scratch[i * 8+7] = if (x-1>0&&y-1>0&&z-1>0) MoveCalc(i, I(x - 1, y-1, z-1)) else 0.0
        }
    }
        inline fun WriteMoveScratch18Old(scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
            IXYZiter{i,x,y,z->
                scratch[i*18]=if(x+1<xDim)MoveCalc(i,I(x+1,y,z))else 0.0
                scratch[i*18+1]=if(x-1>=0)MoveCalc(i,I(x-1,y,z))else 0.0
                scratch[i*18+2]=if(y+1<yDim)MoveCalc(i,I(x,y+1,z))else 0.0
                scratch[i*18+3]=if(y-1>=0)MoveCalc(i,I(x,y-1,z))else 0.0
                scratch[i*18+4]=if(z+1<zDim)MoveCalc(i,I(x,y,z+1))else 0.0
                scratch[i*18+5]=if(z-1>=0)MoveCalc(i,I(x,y,z-1))else 0.0
                scratch[i*18+6]=if(x+1<xDim && y+1<yDim)MoveCalc(i,I(x+1,y+1,z))else 0.0
                scratch[i*18+7]=if(x+1<xDim && y-1>=0)MoveCalc(i,I(x+1,y-1,z))else 0.0
                scratch[i*18+8]=if(x+1<xDim && z+1<zDim)MoveCalc(i,I(x+1,y,z+1))else 0.0
                scratch[i*18+9]=if(x+1<xDim && z-1>=0)MoveCalc(i,I(x+1,y,z-1))else 0.0
                scratch[i*18+10]=if(x-1>=0 && y+1<yDim)MoveCalc(i,I(x-1,y+1,z))else 0.0
                scratch[i*18+11]=if(x-1>=0 && y-1>=0)MoveCalc(i,I(x-1,y-1,z))else 0.0
                scratch[i*18+12]=if(x-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y,z+1))else 0.0
                scratch[i*18+13]=if(x-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y,z-1))else 0.0
                scratch[i*18+14]=if(y+1<yDim && z+1<zDim)MoveCalc(i,I(x,y+1,z+1))else 0.0
                scratch[i*18+15]=if(y+1<yDim && z-1>=0)MoveCalc(i,I(x,y+1,z-1))else 0.0
                scratch[i*18+16]=if(y-1>=0 && z+1<zDim)MoveCalc(i,I(x,y-1,z+1))else 0.0
                scratch[i*18+17]=if(y-1>=0 && z-1>=0)MoveCalc(i,I(x,y-1,z-1))else 0.0
            }
    }
    inline fun WriteMoveScratch26Old(scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
        IXYZiter{i,x,y,z->
            scratch[i*26]=if(x+1<xDim)MoveCalc(i,I(x+1,y,z))else 0.0
            scratch[i*26+1]=if(x-1>=0)MoveCalc(i,I(x-1,y,z))else 0.0
            scratch[i*26+2]=if(y+1<yDim)MoveCalc(i,I(x,y+1,z))else 0.0
            scratch[i*26+3]=if(y-1>=0)MoveCalc(i,I(x,y-1,z))else 0.0
            scratch[i*26+4]=if(z+1<zDim)MoveCalc(i,I(x,y,z+1))else 0.0
            scratch[i*26+5]=if(z-1>=0)MoveCalc(i,I(x,y,z-1))else 0.0
            scratch[i*26+6]=if(x+1<xDim && y+1<yDim)MoveCalc(i,I(x+1,y+1,z))else 0.0
            scratch[i*26+7]=if(x+1<xDim && y-1>=0)MoveCalc(i,I(x+1,y-1,z))else 0.0
            scratch[i*26+8]=if(x+1<xDim && z+1<zDim)MoveCalc(i,I(x+1,y,z+1))else 0.0
            scratch[i*26+9]=if(x+1<xDim && z-1>=0)MoveCalc(i,I(x+1,y,z-1))else 0.0
            scratch[i*26+10]=if(x-1>=0 && y+1<yDim)MoveCalc(i,I(x-1,y+1,z))else 0.0
            scratch[i*26+11]=if(x-1>=0 && y-1>=0)MoveCalc(i,I(x-1,y-1,z))else 0.0
            scratch[i*26+12]=if(x-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y,z+1))else 0.0
            scratch[i*26+13]=if(x-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y,z-1))else 0.0
            scratch[i*26+14]=if(y+1<yDim && z+1<zDim)MoveCalc(i,I(x,y+1,z+1))else 0.0
            scratch[i*26+15]=if(y+1<yDim && z-1>=0)MoveCalc(i,I(x,y+1,z-1))else 0.0
            scratch[i*26+16]=if(y-1>=0 && z+1<zDim)MoveCalc(i,I(x,y-1,z+1))else 0.0
            scratch[i*26+17]=if(y-1>=0 && z-1>=0)MoveCalc(i,I(x,y-1,z-1))else 0.0

            scratch[i*26+18]=if(x+1<xDim && y+1<yDim && z+1<zDim)MoveCalc(i,I(x+1,y+1,z+1))else 0.0
            scratch[i*26+19]=if(x+1<xDim && y+1<yDim && z-1>=0)MoveCalc(i,I(x+1,y+1,z-1))else 0.0
            scratch[i*26+20]=if(x+1<xDim && y-1>=0 && z+1<zDim)MoveCalc(i,I(x+1,y-1,z+1))else 0.0
            scratch[i*26+21]=if(x+1<xDim && y-1>=0 && z-1>=0)MoveCalc(i,I(x+1,y-1,z-1))else 0.0

            scratch[i*26+22]=if(x-1>=0 && y+1<yDim && z+1<zDim)MoveCalc(i,I(x-1,y+1,z+1))else 0.0
            scratch[i*26+23]=if(x-1>=0 && y+1<yDim && z-1>=0)MoveCalc(i,I(x-1,y+1,z-1))else 0.0
            scratch[i*26+24]=if(x-1>=0 && y-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y-1,z+1))else 0.0
            scratch[i*26+25]=if(x-1>=0 && y-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y-1,z-1))else 0.0
        }
    }
    inline fun WriteMoveScratch6New(i:Int,x:Int,y:Int,z:Int,scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
        scratch[i * 26] = if (x + 1 < xDim) MoveCalc(i, I(x + 1, y, z)) else 0.0
        scratch[i * 26 + 1] = if (x - 1 > 0) MoveCalc(i, I(x - 1, y, z)) else 0.0
        scratch[i * 26 + 2] = if (y + 1 < yDim) MoveCalc(i, I(x, y + 1, z)) else 0.0
        scratch[i * 26 + 3] = if (y - 1 > 0) MoveCalc(i, I(x, y - 1, z)) else 0.0
        scratch[i * 26 + 4] = if (z + 1 < zDim) MoveCalc(i, I(x, y, z + 1)) else 0.0
        scratch[i * 26 + 5] = if (z - 1 > 0) MoveCalc(i, I(x, y, z - 1)) else 0.0
    }

    inline fun WriteMoveScratch6New2(i:Int,x:Int,y:Int,z:Int,scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
        scratch[i * 6] = if (x + 1 < xDim) MoveCalc(i, I(x + 1, y, z)) else 0.0
        scratch[i * 6 + 1] = if (x - 1 > 0) MoveCalc(i, I(x - 1, y, z)) else 0.0
        scratch[i * 6 + 2] = if (y + 1 < yDim) MoveCalc(i, I(x, y + 1, z)) else 0.0
        scratch[i * 6 + 3] = if (y - 1 > 0) MoveCalc(i, I(x, y - 1, z)) else 0.0
        scratch[i * 6 + 4] = if (z + 1 < zDim) MoveCalc(i, I(x, y, z + 1)) else 0.0
        scratch[i * 6 + 5] = if (z - 1 > 0) MoveCalc(i, I(x, y, z - 1)) else 0.0
    }

    inline fun WriteMoveScratch26New(i:Int,x:Int,y:Int,z:Int,scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
        scratch[i*26]=if(x+1<xDim)MoveCalc(i,I(x+1,y,z))else 0.0
        scratch[i*26+1]=if(x-1>=0)MoveCalc(i,I(x-1,y,z))else 0.0
        scratch[i*26+2]=if(y+1<yDim)MoveCalc(i,I(x,y+1,z))else 0.0
        scratch[i*26+3]=if(y-1>=0)MoveCalc(i,I(x,y-1,z))else 0.0
        scratch[i*26+4]=if(z+1<zDim)MoveCalc(i,I(x,y,z+1))else 0.0
        scratch[i*26+5]=if(z-1>=0)MoveCalc(i,I(x,y,z-1))else 0.0
        scratch[i*26+6]=if(x+1<xDim && y+1<yDim)MoveCalc(i,I(x+1,y+1,z))else 0.0
        scratch[i*26+7]=if(x+1<xDim && y-1>=0)MoveCalc(i,I(x+1,y-1,z))else 0.0
        scratch[i*26+8]=if(x+1<xDim && z+1<zDim)MoveCalc(i,I(x+1,y,z+1))else 0.0
        scratch[i*26+9]=if(x+1<xDim && z-1>=0)MoveCalc(i,I(x+1,y,z-1))else 0.0
        scratch[i*26+10]=if(x-1>=0 && y+1<yDim)MoveCalc(i,I(x-1,y+1,z))else 0.0
        scratch[i*26+11]=if(x-1>=0 && y-1>=0)MoveCalc(i,I(x-1,y-1,z))else 0.0
        scratch[i*26+12]=if(x-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y,z+1))else 0.0
        scratch[i*26+13]=if(x-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y,z-1))else 0.0
        scratch[i*26+14]=if(y+1<yDim && z+1<zDim)MoveCalc(i,I(x,y+1,z+1))else 0.0
        scratch[i*26+15]=if(y+1<yDim && z-1>=0)MoveCalc(i,I(x,y+1,z-1))else 0.0
        scratch[i*26+16]=if(y-1>=0 && z+1<zDim)MoveCalc(i,I(x,y-1,z+1))else 0.0
        scratch[i*26+17]=if(y-1>=0 && z-1>=0)MoveCalc(i,I(x,y-1,z-1))else 0.0

        scratch[i*26+18]=if(x+1<xDim && y+1<yDim && z+1<zDim)MoveCalc(i,I(x+1,y+1,z+1))else 0.0
        scratch[i*26+19]=if(x+1<xDim && y+1<yDim && z-1>=0)MoveCalc(i,I(x+1,y+1,z-1))else 0.0
        scratch[i*26+20]=if(x+1<xDim && y-1>=0 && z+1<zDim)MoveCalc(i,I(x+1,y-1,z+1))else 0.0
        scratch[i*26+21]=if(x+1<xDim && y-1>=0 && z-1>=0)MoveCalc(i,I(x+1,y-1,z-1))else 0.0

        scratch[i*26+22]=if(x-1>=0 && y+1<yDim && z+1<zDim)MoveCalc(i,I(x-1,y+1,z+1))else 0.0
        scratch[i*26+23]=if(x-1>=0 && y+1<yDim && z-1>=0)MoveCalc(i,I(x-1,y+1,z-1))else 0.0
        scratch[i*26+24]=if(x-1>=0 && y-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y-1,z+1))else 0.0
        scratch[i*26+25]=if(x-1>=0 && y-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y-1,z-1))else 0.0
    }
    inline fun WriteMoveScratch14New(i:Int,x:Int,y:Int,z:Int,scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
        scratch[i*14]=if(x+1<xDim)MoveCalc(i,I(x+1,y,z))else 0.0
        scratch[i*14+1]=if(x-1>=0)MoveCalc(i,I(x-1,y,z))else 0.0
        scratch[i*14+2]=if(y+1<yDim)MoveCalc(i,I(x,y+1,z))else 0.0
        scratch[i*14+3]=if(y-1>=0)MoveCalc(i,I(x,y-1,z))else 0.0
        scratch[i*14+4]=if(z+1<zDim)MoveCalc(i,I(x,y,z+1))else 0.0
        scratch[i*14+5]=if(z-1>=0)MoveCalc(i,I(x,y,z-1))else 0.0

        scratch[i*14+6]=if(x+1<xDim && y+1<yDim && z+1<zDim)MoveCalc(i,I(x+1,y+1,z+1))else 0.0
        scratch[i*14+7]=if(x+1<xDim && y+1<yDim && z-1>=0)MoveCalc(i,I(x+1,y+1,z-1))else 0.0
        scratch[i*14+8]=if(x+1<xDim && y-1>=0 && z+1<zDim)MoveCalc(i,I(x+1,y-1,z+1))else 0.0
        scratch[i*14+9]=if(x+1<xDim && y-1>=0 && z-1>=0)MoveCalc(i,I(x+1,y-1,z-1))else 0.0

        scratch[i*14+10]=if(x-1>=0 && y+1<yDim && z+1<zDim)MoveCalc(i,I(x-1,y+1,z+1))else 0.0
        scratch[i*14+11]=if(x-1>=0 && y+1<yDim && z-1>=0)MoveCalc(i,I(x-1,y+1,z-1))else 0.0
        scratch[i*14+12]=if(x-1>=0 && y-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y-1,z+1))else 0.0
        scratch[i*14+13]=if(x-1>=0 && y-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y-1,z-1))else 0.0
    }
    inline fun WriteMoveScratch18New(i:Int,x:Int,y:Int,z:Int,scratch:DoubleArray,crossinline MoveCalc:(i0:Int,i1:Int)->Double){
            scratch[i*18]=if(x+1<xDim)MoveCalc(i,I(x+1,y,z))else 0.0
            scratch[i*18+1]=if(x-1>=0)MoveCalc(i,I(x-1,y,z))else 0.0
            scratch[i*18+2]=if(y+1<yDim)MoveCalc(i,I(x,y+1,z))else 0.0
            scratch[i*18+3]=if(y-1>=0)MoveCalc(i,I(x,y-1,z))else 0.0
            scratch[i*18+4]=if(z+1<zDim)MoveCalc(i,I(x,y,z+1))else 0.0
            scratch[i*18+5]=if(z-1>=0)MoveCalc(i,I(x,y,z-1))else 0.0
            scratch[i*18+6]=if(x+1<xDim && y+1<yDim)MoveCalc(i,I(x+1,y+1,z))else 0.0
            scratch[i*18+7]=if(x+1<xDim && y-1>=0)MoveCalc(i,I(x+1,y-1,z))else 0.0
            scratch[i*18+8]=if(x+1<xDim && z+1<zDim)MoveCalc(i,I(x+1,y,z+1))else 0.0
            scratch[i*18+9]=if(x+1<xDim && z-1>=0)MoveCalc(i,I(x+1,y,z-1))else 0.0
            scratch[i*18+10]=if(x-1>=0 && y+1<yDim)MoveCalc(i,I(x-1,y+1,z))else 0.0
            scratch[i*18+11]=if(x-1>=0 && y-1>=0)MoveCalc(i,I(x-1,y-1,z))else 0.0
            scratch[i*18+12]=if(x-1>=0 && z+1<zDim)MoveCalc(i,I(x-1,y,z+1))else 0.0
            scratch[i*18+13]=if(x-1>=0 && z-1>=0)MoveCalc(i,I(x-1,y,z-1))else 0.0
            scratch[i*18+14]=if(y+1<yDim && z+1<zDim)MoveCalc(i,I(x,y+1,z+1))else 0.0
            scratch[i*18+15]=if(y+1<yDim && z-1>=0)MoveCalc(i,I(x,y+1,z-1))else 0.0
            scratch[i*18+16]=if(y-1>=0 && z+1<zDim)MoveCalc(i,I(x,y-1,z+1))else 0.0
            scratch[i*18+17]=if(y-1>=0 && z-1>=0)MoveCalc(i,I(x,y-1,z-1))else 0.0
    }

    inline fun WriteMoveScratch6(scratch:DoubleArray,crossinline MoveCalc:(i:Int)->Double) {
        IXYZiter { i, x, y, z ->
            scratch[i * 6] = if (x + 1 < xDim) MoveCalc(I(x + 1, y, z)) else 0.0
            scratch[i * 6 + 1] = if (x - 1 > 0) MoveCalc(I(x - 1, y, z)) else 0.0
            scratch[i * 6 + 2] = if (y + 1 < yDim) MoveCalc(I(x, y + 1, z)) else 0.0
            scratch[i * 6 + 3] = if (y - 1 > 0) MoveCalc(I(x, y - 1, z)) else 0.0
            scratch[i * 6 + 4] = if (z + 1 < zDim) MoveCalc(I(x, y, z + 1)) else 0.0
            scratch[i * 6 + 5] = if (z - 1 > 0) MoveCalc(I(x, y, z - 1)) else 0.0
        }
    }
    inline fun WriteMoveScratch18(scratch:DoubleArray,crossinline MoveCalc:(i:Int)->Double){
        IXYZiter{i,x,y,z->
            scratch[i*18]=if(x+1<xDim)MoveCalc(I(x+1,y,z))else 0.0
            scratch[i*18+1]=if(x-1>=0)MoveCalc(I(x-1,y,z))else 0.0
            scratch[i*18+2]=if(y+1<yDim)MoveCalc(I(x,y+1,z))else 0.0
            scratch[i*18+3]=if(y-1>=0)MoveCalc(I(x,y-1,z))else 0.0
            scratch[i*18+4]=if(z+1<zDim)MoveCalc(I(x,y,z+1))else 0.0
            scratch[i*18+5]=if(z-1>=0)MoveCalc(I(x,y,z-1))else 0.0
            scratch[i*18+6]=if(x+1<xDim && y+1<yDim)MoveCalc(I(x+1,y+1,z))else 0.0
            scratch[i*18+7]=if(x+1<xDim && y-1>=0)MoveCalc(I(x+1,y-1,z))else 0.0
            scratch[i*18+8]=if(x+1<xDim && z+1<zDim)MoveCalc(I(x+1,y,z+1))else 0.0
            scratch[i*18+9]=if(x+1<xDim && z-1>=0)MoveCalc(I(x+1,y,z-1))else 0.0
            scratch[i*18+10]=if(x-1>=0 && y+1<yDim)MoveCalc(I(x-1,y+1,z))else 0.0
            scratch[i*18+11]=if(x-1>=0 && y-1>=0)MoveCalc(I(x-1,y-1,z))else 0.0
            scratch[i*18+12]=if(x-1>=0 && z+1<zDim)MoveCalc(I(x-1,y,z+1))else 0.0
            scratch[i*18+13]=if(x-1>=0 && z-1>=0)MoveCalc(I(x-1,y,z-1))else 0.0
            scratch[i*18+14]=if(y+1<yDim && z+1<zDim)MoveCalc(I(x,y+1,z+1))else 0.0
            scratch[i*18+15]=if(y+1<yDim && z-1>=0)MoveCalc(I(x,y+1,z-1))else 0.0
            scratch[i*18+16]=if(y-1>=0 && z+1<zDim)MoveCalc(I(x,y-1,z+1))else 0.0
            scratch[i*18+17]=if(y-1>=0 && z-1>=0)MoveCalc(I(x,y-1,z-1))else 0.0
        }
    }

}

