import HAL.GridsAndAgents.*
import HAL.Interfaces.Grid3D
import HAL.Tools.Modularity.VarSet
import HAL.Tools.MultinomialCalc
import _Raf._Thesis.*
import java.lang.IllegalArgumentException
import java.lang.IllegalStateException
import java.util.*
import kotlin.math.*

open class Mod(){
    open fun Init(){}
    open fun StepTrans(){}
    open fun StepPre(){}
    open fun StepMove(){}
    open fun StepDivDie(){}
    open fun StepPost(){}
    open fun End(){}
}

class PDESet(val firstPDE:PDE,val maxSteps:Int,maxDelta:Double){
    val maxDeltas=ArrayList<Double>()
    val pdeList=ArrayList<PDE>()
    val StepFns=ArrayList<()->Unit>()
    var stepping=false
    init{
        AddPDE(firstPDE,maxDelta)
    }

    fun AddPDE(pde:PDE,maxDelta:Double){
        maxDeltas.add(maxDelta)
        pdeList.add(firstPDE)
    }

    fun Step(){
        stepping=true
        for(i in 0 until maxSteps) {
            for(Step in StepFns) Step()
            var breaking=true
            for((i,pde) in pdeList.withIndex()) {
                val delta=pde.MaxDelta()
                pde.Update()
//                println("${pde.GetAvg()} ${delta}")
                if(maxDeltas[i]>0&&delta>maxDeltas[i]) breaking=false
            }
            if(breaking) break
        }
    }

    fun AddStepFn(Step:()->Unit){
        StepFns.add(Step)
    }
}

fun MapTypes(types:List<String>,mapping:P,printOnError:Boolean=true):Double?{
    for(type in types){
        if(mapping.containsKey(type)){
            return mapping[type]
        }
    }
    if(printOnError) println("no entry from $types found in ${mapping.keys}")
    return null
}
//todo: add way to make custom counts of types (using keywords) at the start of timesteps
val OTHER=0
val MOVE=1
val DIV_DIE=2
val TRANS=3

//todo: implement faster movement function...
/*

shuffle list of moore hoods to move to
clear 0s and 1s array, put moore hoods into 0s and 1s array

    get probs from mods summed
- use special function to iterate over inds and write into scratch

    apply probs to move simultaneously
- loop over inds and move from scratch with similar special function

 */
public class PopGrid(xDim:Int,yDim:Int,zDim:Int,val types:List<String>,val G:GenericPopModel,val hoodLen:Int):VarSet,PopulationGrid3D(xDim,yDim,zDim){
    private var Divs:Grid3Dlong?=null
    private var Deads:Grid3Dlong?=null
    private var Moves:Grid3Dlong?=null
    private var Muts:Grid3Dlong?=null
    var hoodSize=hoodLen;
    //val diagMove=1.0/sqrt(2.0)
    val diagMove=0.1
    val diagMove2=1.0/sqrt(3.0)
    val diagMove3=1.0/(2.0/sqrt(3.0))
    private val divideProbs=DoubleArray(length){2.0}
    val surviveProbs=DoubleArray(length){1.0}
    //val moveProbs=DoubleArray(length*7)//move probs (multiply stay probs (total of move probs)
    val moveProbs=DoubleArray((hoodSize+1)*length)//move probs (multiply stay probs (total of move probs)
    var transitionProbs:Array<DoubleArray?>?=null//
    private var vars:DoubleArray?=null
    var state=OTHER
    var id:Int=-1
    fun TrackDivs():Grid3Dlong {Divs=Divs?:Grid3Dlong(xDim, yDim, zDim);return Divs!!}
    fun TrackDeads():Grid3Dlong{Deads=Deads?:Grid3Dlong(xDim, yDim, zDim);return Deads!!}
    fun TrackMoves():Grid3Dlong{Moves=Moves?:Grid3Dlong(xDim, yDim, zDim);return Moves!!}
    fun TrackMuts():Grid3Dlong{Muts=Muts?:Grid3Dlong(xDim, yDim, zDim);return Muts!!}
    fun DivideProb(i:Int): Double {
        return if(divideProbs[i]<2) divideProbs[i] else 0.0

    }
    fun ChangeParam(iParam:Int,value:Double){
        vars!![iParam]=value
    }
    override fun Move(iFrom:Int,iTo:Int,pop:Int) {
        super.Move(iFrom,iTo,pop)
        Moves?.let{it[iTo]+=pop.toLong()}
    }

    fun GetDivCount(i:Int):Long { return Divs!!.get(i) }

    fun GetDieCount(i:Int):Long {return Deads!!.get(i)}

    fun GetMoveCount(i:Int):Long {return Moves!!.get(i)}

    fun GetMutCount(i:Int):Long {return Muts!!.get(i)}


    fun Var(i:Int):Double{
        return vars!![i]
    }
    fun Die(i:Int,pop:Int){
        super.Add(i,-pop)
        Deads?.let{it[i]+=pop.toLong()}
    }
    fun Divide(i:Int,pop:Int){
        if(i>length){
            println("here!")
        }
        super.Add(i,pop)
        Divs?.let{it[i]+=pop.toLong()}
    }

    fun AddAgents(i:Int,pop:Int){
        super.Add(i,pop)
    }

    fun AddAgentsCentered(pop:Int){
        super.Add(xDim/2,yDim/2,zDim/2,pop)
    }
    fun ResetTransitions(){
        for(i in this){
            transitionProbs!!.forEachIndexed {j,arr->
                arr?.set(i,1.0)
//                arr[i]=1.0
//                if(i==id) {
//                    arr[]
//                    Arrays.fill(arr,1.0)
//                } else if(arr!=null) {
//                    Arrays.fill(arr,1.0)
//                }
            }
        }
    }

    fun ResetCounts(){
        Divs?.SetAll(0)
        Deads?.SetAll(0)
        Moves?.SetAll(0)
        Muts?.SetAll(0)
    }

    fun ResetMoves(){
        for(i in moveProbs.indices){
            moveProbs[i]=0.0
        }
//        var ct=0
//        for(i in this){
//            moveProbs[i*(hoodSize+1)]=1.0
//            ct++
//            for(j in 1 until hoodSize+1){
//                moveProbs[i*(hoodSize+1)+j]=0.0
//            }
//            if(ct>length){
//                ct=0
//            }
//        }
//        Arrays.fill(moveProbs,0.0)
//        for(i in 0 until length) {
//            moveProbs[i*(hoodSize+1)]=1.0
//        }

    }

    //NEED TO REFACTOR THIS FUNCTION TO HAPPEN TO OCCUPIED POPS ONLY, AND SPLIT TO RESET MOVES AND RESET TRANSITIONS!!
    fun ResetFields() {
//        for(i in this) {
//            moveProbs[i*(hoodSize+1)]=1.0
//            for(j in 1 until hoodSize+1){
//                moveProbs[i*(hoodSize+1)+j]=0.0
//            }
            Arrays.fill(moveProbs,0.0)
            for(i in 0 until length) {
                moveProbs[i*(hoodSize+1)]=1.0
            }
        ResetTransitions()
//        }
//        transitionProbs!!.forEachIndexed {i,arr->
//            if(i==id) {
//                Arrays.fill(arr,1.0)
//            } else if(arr!=null) {
//                Arrays.fill(arr,1.0)
//            }
//        }
    }

//    inline fun AddMove(i:Int,x:Int,y:Int,z:Int,MoveCalc:(iFrom:Int,iTo:Int)->Double){
//        var right=0.0;var left=0.0;var up=0.0;var down=0.0;var inward=0.0;var outward=0.0
//        if(x<xDim-1) right=MoveCalc(i,I(x+1,y,z))
//        if(x>0) left=MoveCalc(i,I(x-1,y,z))
//        if(y<yDim-1) up=MoveCalc(i,I(x,y+1,z))
//        if(y>0) down=MoveCalc(i,I(x,y-1,z))
//        if(z<zDim-1) inward=MoveCalc(i,I(x,y,z+1))
//        if(z>0) outward=MoveCalc(i,I(x,y,z-1))
//        AddMove(i, right, left, up, down, inward, outward)
//    }
//    inline fun AddMove(i:Int,MoveCalc:(iFrom:Int,iDir:Int)->Double){
//        val right=MoveCalc(i,0)
//        val left=MoveCalc(i,1)
//        val up=MoveCalc(i,2)
//        val down=MoveCalc(i,3)
//        val inward=MoveCalc(i,4)
//        val outward=MoveCalc(i,5)
//        AddMove(i, right, left, up, down, inward, outward)
//    }

//    fun AddMove(i:Int,right:Double,left:Double,up:Double,down:Double,inward:Double,outward:Double){
//        assert(state==MOVE)
//        val i=i*7
//        val total=right+left+up+down+inward+outward
//        moveProbs[i]*=(1-total)
////        moveProbs[i]=1.0;
//        moveProbs[i+1]+=right
//        moveProbs[i+2]+=left
//        moveProbs[i+3]+=up
//        moveProbs[i+4]+=down
//        moveProbs[i+5]+=inward
//        moveProbs[i+6]+=outward
//    }

//    inline fun AddMoveGrad(i:Int,MoveCalc:(iFrom:Int,iDir:Int)->Double){
//        AddMove(i,MoveCalc(i,0),MoveCalc(i,1),MoveCalc(i,2))
//    }

//    fun AddMove(i:Int,gradRightLeft:Double,gradUpDown:Double,gradInOut:Double){
//        var right=0.0;var left=0.0;var up=0.0;var down=0.0;var inward=0.0;var outward=0.0
//        if(gradRightLeft>=0) right=gradRightLeft
//        else left=-gradRightLeft
//        if(gradUpDown>=0) up=gradUpDown
//        else down=-gradUpDown
//        if(gradInOut>=0)inward=gradInOut
//        else outward=-gradInOut
//        AddMove(i,right,left, up, down, inward, outward)
//    }
    //right left up down inward outward

    inline fun AddMove6(i:Int,p1:Double,p2:Double,p3:Double,p4:Double,p5:Double,p6:Double){
        moveProbs[i*(hoodSize)]+=p1
        moveProbs[i*(hoodSize)+1]+=p2
        moveProbs[i*(hoodSize)+2]+=p3
        moveProbs[i*(hoodSize)+3]+=p4
        moveProbs[i*(hoodSize)+4]+=p5
        moveProbs[i*(hoodSize)+5]+=p6
        val sum=p1+p2+p3+p4+p5+p6
        if(sum>1.0) throw Exception("Adding Move Probs that sum over 1! p1:$p1 p2:$p2 p3:$p3 p4:$p4 p5:$p5 p6:$p6")
        moveProbs[i*(hoodSize+1)]*=1.0-sum
    }
    inline fun AddMoveN(i:Int,n:Int,scratch: DoubleArray,scalar:Double){
        var sum=0.0
        hoodSize=n
        for(j in 0 until n){
            val v=scratch[i*n+j]*scalar
            moveProbs[i*(hoodSize)+j]+=v
            sum+=v
        }
        if(sum>1.0) throw Exception("Adding Move Probs that sum over 1! $sum")
        //moveProbs[i*(hoodSize+1)]*=1.0-sum
    }
    inline fun AddMoveN2(i:Int,scratch: DoubleArray,scalar6:Double,scalar12:Double,scalar8:Double){
        //var sum=0.0
        for(j in 0 until 6) moveProbs[i*26+j]=scratch[i*26+j]*scalar6
        for(j in 0 until 12) moveProbs[i*26+6+j]=scratch[i*26+j+6]*scalar12
        for(j in 0 until 8) moveProbs[i*26+18+j]=scratch[i*26+j+18]*scalar8
        //if(sum>1.0) throw Exception("Adding Move Probs that sum over 1! $sum")
        //moveProbs[i*(hoodSize+1)]*=1.0-sum
    }
    inline fun AddMoveN3(i:Int,scratch: DoubleArray,scalar6:Double,scalar8:Double){
        //var sum=0.0
        for(j in 0 until 6) moveProbs[i*14+j]=scratch[i*14+j]*scalar6
        for(j in 0 until 8) moveProbs[i*14+6+j]=scratch[i*14+j+6]*scalar8
        //if(sum>1.0) throw Exception("Adding Move Probs that sum over 1! $sum")
        //moveProbs[i*(hoodSize+1)]*=1.0-sum
    }
    inline fun AddMoveN4(i:Int,scratch: DoubleArray,scalar6:Double,scalar12:Double){
        //var sum=0.0
        for(j in 0 until 6) moveProbs[i*18+j]=scratch[i*18+j]*scalar6
        for(j in 0 until 12) moveProbs[i*18+6+j]=scratch[i*18+j+6]*scalar12
        //if(sum>1.0) throw Exception("Adding Move Probs that sum over 1! $sum")
        //moveProbs[i*(hoodSize+1)]*=1.0-sum
    }
    inline fun AddMove18(i:Int,p1:Double,p2:Double,p3:Double,p4:Double,p5:Double,p6:Double,p7:Double,p8:Double,p9:Double,p10:Double,p11:Double,p12:Double,p13:Double,p14:Double,p15:Double,p16:Double,p17:Double,p18:Double){
        moveProbs[i*(hoodSize)]+=p1
        moveProbs[i*(hoodSize)+1]+=p2
        moveProbs[i*(hoodSize)+2]+=p3
        moveProbs[i*(hoodSize)+3]+=p4
        moveProbs[i*(hoodSize)+4]+=p5
        moveProbs[i*(hoodSize)+5]+=p6
        moveProbs[i*(hoodSize)+6]+=p7
        moveProbs[i*(hoodSize)+7]+=p8
        moveProbs[i*(hoodSize)+8]+=p9
        moveProbs[i*(hoodSize)+9]+=p10
        moveProbs[i*(hoodSize)+10]+=p11
        moveProbs[i*(hoodSize)+11]+=p12
        moveProbs[i*(hoodSize)+12]+=p13
        moveProbs[i*(hoodSize)+13]+=p14
        moveProbs[i*(hoodSize)+14]+=p15
        moveProbs[i*(hoodSize)+15]+=p16
        moveProbs[i*(hoodSize)+16]+=p17
        moveProbs[i*(hoodSize)+17]+=p18
        val sum=p1+p2+p3+p4+p5+p6+p7+p8+p9+p10+p11+p12+p13+p14+p15+p16+p17+p18
        if(sum>1.0) throw Exception("Adding Move Probs that sum over 1! p1:$p1 p2:$p2 p3:$p3 p4:$p4 p5:$p5 p6:$p6...")
        moveProbs[i*(hoodSize+1)]*=1.0-sum
    }

//    inline fun AddMoveOld(i:Int,x:Int,y:Int,z:Int,crossinline MoveCalc:(x0:Int,y0:Int,z0:Int,x1:Int,y1:Int,z1:Int)->Double){
//        var j=1
//        var sum=0.0
//        ApplyHood(GetMoveHood(i),x,y,z) {x2,y2,z2->
////            val prob=if(j<=6)MoveCalc(x,y,z,x2,y2,z2) else MoveCalc(x,y,z,x2,y2,z2)*diagMove3
//            val prob=if(j<=6) MoveCalc(x,y,z,x2,y2,z2) else if(j<=18) MoveCalc(x,y,z,x2,y2,z2)*diagMove else MoveCalc(x,y,z,x2,y2,z2)*diagMove2
//            sum+=prob
//            moveProbs[i*(hoodSize+1)+j]+=prob
//            j++
//        }
//        moveProbs[i*(hoodSize+1)]*=1.0-sum
//    }

//    inline fun AddMove(i:Int,x:Int,y:Int,z:Int,crossinline MoveCalc:(x0:Int,y0:Int,z0:Int,x1:Int,y1:Int,z1:Int)->Double){
//        var j=1
//        var sum=0.0
//        ApplyHood(GetMoveHood(i),x,y,z) {x2,y2,z2->
////            val prob=if(j<=6)MoveCalc(x,y,z,x2,y2,z2) else MoveCalc(x,y,z,x2,y2,z2)*diagMove3
//            val prob=if(j<=6) MoveCalc(x,y,z,x2,y2,z2) else if(j<=18) MoveCalc(x,y,z,x2,y2,z2)*diagMove else MoveCalc(x,y,z,x2,y2,z2)*diagMove2
//            sum+=prob
//            moveProbs[i*(hoodSize+1)+j]*=(1.0-prob)
//            j++
//        }
//        moveProbs[i*(hoodSize+1)]=1.0
//    }

    fun AddTransition(i:Int,to:PopGrid,prob:Double){
        AddTransition(i,to.id,prob)
    }
    fun AddTransition(i:Int,idTo:Int,prob:Double){
        if(state!=TRANS)throw IllegalStateException("Can't add Transition without overriding AddTrans")
        if(idTo==id)throw IllegalArgumentException("Can't add transition to self!")
        if(prob !in 0.0..1.0)throw IllegalArgumentException("Probability outside 0-1 range!")
        if(prob==0.0){return}
        if(transitionProbs!![idTo]==null){ transitionProbs!![idTo]=DoubleArray(length){1.0} }
        transitionProbs!![idTo]!![i]*=(1-prob)
        transitionProbs!![id]!![i]=0.0
    }
    //fun AddTransitionOld(i:Int,idTo:Int,prob:Double){
    //    if(state!=TRANS)throw IllegalStateException("Can't add Transition without overriding AddTrans")
    //    if(idTo==id)throw IllegalArgumentException("Can't add transition to self!")
    //    if(prob !in 0.0..1.0)throw IllegalArgumentException("Probability outside 0-1 range!")
    //    if(prob==0.0){return}
    //    if(transitionProbs!![idTo]==null){ transitionProbs!![idTo]=DoubleArray(length) }
    //    transitionProbs!![idTo]!![i]+=prob
    //    transitionProbs!![id]!![i]*=1-prob
    //}

    fun AddDivide(i:Int,prob:Double){
//        if(state!=DIV_DIE)throw IllegalStateException("Can't add Divide Prob without overriding AddDivide")
        if(prob !in 0.0..1.0)
            throw IllegalArgumentException("Divide Prob outside legal range (0-1): $prob")
        divideProbs[i]=min(divideProbs[i],prob)
    }

    fun AddDie(i:Int,prob:Double){
//        if(state!=DIV_DIE)throw IllegalStateException("Can't add Die Prob without overriding AddDivide")
        if(prob !in 0.0..1.0)throw IllegalArgumentException("Die Prob outside legal range (0-1): $prob")
        surviveProbs[i]*=(1-prob)
    }

//    fun StepTransitions(mn:MultinomialCalc,grids:List<PopGrid>){
//        assert(state==TRANS)
//        for(i in this) if(transitionProbs!![id]!![i]<1.0)
//    }

    fun StepMoves(mn:MultinomialCalc){
        assert(state==MOVE)
        for(i in this){
            //if(moveProbs[i*7]<1.0)
            ApplyMove6(i,ItoX(i),ItoY(i),ItoZ(i),mn)
        }
    }

    fun StepDivDieTrans(mn:MultinomialCalc,grids:List<PopGrid>) {
        assert(state==DIV_DIE)
        for(i in this){
            var diePop=0
            var divPop=0
            val pop=Get(i)
            if(surviveProbs[i]<1.0){
                diePop=mn.Binomial(pop,1-surviveProbs[i])
                Die(i,diePop)
            }
            if(divideProbs[i]!=2.0 && divideProbs[i]!=0.0) {
                divPop=mn.Binomial(pop-diePop,divideProbs[i])
                Divide(i,divPop)
            }
            if(transitionProbs!![id]!![i]<1.0){
                ApplyTransitions(i,divPop,mn,grids)
            }
        }
        Arrays.fill(divideProbs,2.0)
        Arrays.fill(surviveProbs,1.0)
    }

    private fun ApplyTransitions(i:Int,pop:Int,mn:MultinomialCalc,grids:List<PopGrid>){
        mn.Setup(pop)
        for((id2,trans) in transitionProbs!!.withIndex()) {
            if(id2!=id)trans?.let{
                val transPop=mn.Sample(1.0-it[i])
                if(transPop>0) {
                    Move(i,i,grids[id2],transPop)
                    Muts?.let{it[i]+=transPop.toLong()}
                }
            }
        }
    }
    private fun ApplyTransitionOld(i:Int,mn:MultinomialCalc,grids:List<PopGrid>){
        var transSum=0.0
        for((id2,trans) in transitionProbs!!.withIndex()) {
            if(id2!=id)trans?.let{transSum+=it[i]}
        }
        mn.Setup(Get(i))
        val transProb=1-transitionProbs!![id]!![i]
        for((id2,trans) in transitionProbs!!.withIndex()) {
            if(id2!=id && trans!=null && trans[i]>0.0 && mn.popRemaining>0){
                val transPop=mn.Sample(trans[i]*(transProb/transSum))
                if(transPop>0) Move(i,i,grids[id2],transPop)}
        }
    }

    private fun ApplyMove(x:Int,y:Int,z:Int,i:Int,mn:MultinomialCalc) {
        mn.Setup(Get(i))
        val i=i*7
        if(moveProbs[i]>0.0) {
            val moveSum=moveProbs[i+1]+moveProbs[i+2]+moveProbs[i+3]+moveProbs[i+4]+moveProbs[i+5]+moveProbs[i+6]
            val moveProb=1-moveProbs[i]
            if(moveProbs[i+1]>0&&mn.popRemaining>0&&x<xDim-1) {
                val movePop=mn.Sample(moveProbs[i+1]*(moveProb/moveSum))
                if(movePop>0) Move(x,y,z,x+1,y,z,movePop)
            }
            if(moveProbs[i+2]>0&&mn.popRemaining>0&&x>0) {
                val movePop=mn.Sample(moveProbs[i+2]*(moveProb/moveSum))
                if(movePop>0) Move(x,y,z,x-1,y,z,movePop)
            }
            if(moveProbs[i+3]>0&&mn.popRemaining>0&&y<yDim-1) {
                val movePop=mn.Sample(moveProbs[i+3]*(moveProb/moveSum))
                if(movePop>0) Move(x,y,z,x,y+1,z,movePop)
            }
            if(moveProbs[i+4]>0&&mn.popRemaining>0&&y>0) {
                val movePop=mn.Sample(moveProbs[i+4]*(moveProb/moveSum))
                if(movePop>0) Move(x,y,z,x,y-1,z,movePop)
            }
            if(moveProbs[i+5]>0&&mn.popRemaining>0&&z<zDim-1) {
                val movePop=mn.Sample(moveProbs[i+5]*(moveProb/moveSum))
                if(movePop>0) Move(x,y,z,x,y,z+1,movePop)
            }
            if(moveProbs[i+6]>0&&mn.popRemaining>0&&z>0) {
                val movePop=mn.Sample(moveProbs[i+6]*(moveProb/moveSum))
                if(movePop>0) Move(x,y,z,x,y,z-1,movePop)
            }
        }
    }
    private fun ApplyMove2(x:Int,y:Int,z:Int,i:Int,mn:MultinomialCalc) {
        mn.Setup(Get(i))
        val i=i*7
        if(moveProbs[i+1]>0&&x<xDim-1) {
            val movePop=mn.Sample(moveProbs[i+1])
            if(movePop>0) Move(x,y,z,x+1,y,z,movePop)
        }
        if(moveProbs[i+2]>0&&x>0) {
            val movePop=mn.Sample(moveProbs[i+2])
            if(movePop>0) Move(x,y,z,x-1,y,z,movePop)
        }
        if(moveProbs[i+3]>0&&y<yDim-1) {
            val movePop=mn.Sample(moveProbs[i+3])
            if(movePop>0) Move(x,y,z,x,y+1,z,movePop)
        }
        if(moveProbs[i+4]>0&&y>0) {
            val movePop=mn.Sample(moveProbs[i+4])
            if(movePop>0) Move(x,y,z,x,y-1,z,movePop)
        }
        if(moveProbs[i+5]>0&&z<zDim-1) {
            val movePop=mn.Sample(moveProbs[i+5])
            if(movePop>0) Move(x,y,z,x,y,z+1,movePop)
        }
        if(moveProbs[i+6]>0&&z>0) {
            val movePop=mn.Sample(moveProbs[i+6])
            if(movePop>0) Move(x,y,z,x,y,z-1,movePop)
        }
    }
    //PERFORMANCE BOTTLENECK, MIGHT WANT TO OPTIMIZE
//    private fun ApplyMove3(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
//        val i=iloc*(hoodSize+1)
//        val stayProb=moveProbs[i]
//        if(stayProb<1.0){
//            var moveSum=0.0;for(j in i+1 until i+hoodSize+1)moveSum+=moveProbs[j]
//            val moveProb=1-stayProb
//            var j=1
//            mn.Setup(Get(iloc))
//            var totalPop=0
//            ApplyHood(GetMoveHood(i),x,y,z){x2,y2,z2->
//                if(moveProbs[i+j]>0&&mn.popRemaining>0){
//                    val movePop= mn.Sample(moveProbs[i+j]*(moveProb/moveSum))
//                    totalPop+=movePop
//                    if(movePop>0)Move(x,y,z,x2,y2,z2,movePop)
//                }
//                j++
//            }
//        }
//    }

//    private fun ApplyMove4(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc) {
//        val i=iloc*(hoodSize+1)
//        mn.Setup(Get(iloc))
//        var j=1
//        ApplyHood(GetMoveHood(i),x,y,z) {x2,y2,z2->
//            if(moveProbs[i+j]>0&&mn.popRemaining>0) {
//                val movePop=mn.Sample(moveProbs[i+j])
//                if(movePop>0) Move(x,y,z,x2,y2,z2,movePop)
//            }
//            j++
//        }
//    }

//    scratch[i*18]=if(x+1<xDim)MoveCalc(I(x+1,y,z))else 0.0
//    scratch[i*18+1]=if(x-1>=0)MoveCalc(I(x-1,y,z))else 0.0
//    scratch[i*18+2]=if(y+1<yDim)MoveCalc(I(x,y+1,z))else 0.0
//    scratch[i*18+3]=if(y-1>=0)MoveCalc(I(x,y-1,z))else 0.0
//    scratch[i*18+4]=if(z+1<zDim)MoveCalc(I(x,y,z+1))else 0.0
//    scratch[i*18+5]=if(z-1>=0)MoveCalc(I(x,y,z-1))else 0.0
//    scratch[i*18+6]=if(x+1<xDim && y+1<yDim)MoveCalc(I(x+1,y+1,z))else 0.0
//    scratch[i*18+7]=if(x+1<xDim && y-1>=0)MoveCalc(I(x+1,y-1,z))else 0.0
//    scratch[i*18+8]=if(x+1<xDim && z+1<zDim)MoveCalc(I(x+1,y,z+1))else 0.0
//    scratch[i*18+9]=if(x+1<xDim && z-1>=0)MoveCalc(I(x+1,y,z-1))else 0.0
//    scratch[i*18+10]=if(x-1>=0 && y+1<yDim)MoveCalc(I(x-1,y+1,z))else 0.0
//    scratch[i*18+11]=if(x-1>=0 && y-1>=0)MoveCalc(I(x-1,y-1,z))else 0.0
//    scratch[i*18+12]=if(x-1>=0 && z+1<zDim)MoveCalc(I(x-1,y,z+1))else 0.0
//    scratch[i*18+13]=if(x-1>=0 && z-1>=0)MoveCalc(I(x-1,y,z-1))else 0.0
//    scratch[i*18+14]=if(y+1<yDim && z+1<zDim)MoveCalc(I(x,y+1,z+1))else 0.0
//    scratch[i*18+15]=if(y+1<yDim && z-1>=0)MoveCalc(I(x,y+1,z-1))else 0.0
//    scratch[i*18+16]=if(y-1>=0 && z+1<zDim)MoveCalc(I(x,y-1,z+1))else 0.0
//    scratch[i*18+17]=if(y-1>=0 && z-1>=0)MoveCalc(I(x,y-1,z-1))else 0.0


//    fun ApplyMoves6(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
//        var i=iloc*(hoodSize+1)
//        mn.Setup(Get(iloc))
//        if(x+1<xDim) ApplyMoveSampleMN(i+1,x,y,z,x+1,y,z,mn)
//        if(x-1>=0) ApplyMoveSampleMN(i+2,x,y,z,x-1,y,z,mn)
//        if(y+1<yDim) ApplyMoveSampleMN(i+3,x,y,z,x,y+1,z,mn)
//        if(y-1>=0) ApplyMoveSampleMN(i+4,x,y,z,x,y-1,z,mn)
//        if(z+1<zDim) ApplyMoveSampleMN(i+5,x,y,z,x,y,z+1,mn)
//        if(z-1>=0) ApplyMoveSampleMN(i+6,x,y,z,x,y,z-1,mn)
//    }
    fun ApplyMoves6(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
        var i=iloc*(hoodSize)
    val moveSum=SumMoveProbs(iloc,hoodLen)
    if(moveSum==0.0) return
    val pop=mn.Binomial(Get(iloc),moveSum)
    if(pop==0) return
    mn.Setup(pop)
    ApplyMoveSampleMN(i,x,y,z,x+1,y,z,mn,moveSum)
        ApplyMoveSampleMN(i+1,x,y,z,x-1,y,z,mn,moveSum)
        ApplyMoveSampleMN(i+2,x,y,z,x,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+3,x,y,z,x,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+4,x,y,z,x,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+5,x,y,z,x,y,z-1,mn,moveSum)
    }
    fun ApplyMoves8(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
        var i=iloc*(hoodSize)
        val moveSum=SumMoveProbs(iloc,hoodLen)
        if(moveSum==0.0) return
        val pop=mn.Binomial(Get(iloc),moveSum)
        if(pop==0) return
        mn.Setup(pop)
        ApplyMoveSampleMN(i,x,y,z,x+1,y+1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+1,x,y,z,x+1,y+1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+2,x,y,z,x+1,y-1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+3,x,y,z,x+1,y-1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+4,x,y,z,x-1,y+1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+5,x,y,z,x-1,y+1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+6,x,y,z,x-1,y-1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+7,x,y,z,x-1,y-1,z-1,mn,moveSum)
    }

    fun ApplyMoves18(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
        var i=iloc*(hoodSize)
        val moveSum=SumMoveProbs(iloc,hoodLen)
        if(moveSum==0.0) return
        val pop=mn.Binomial(Get(iloc),moveSum)
        if(pop==0) return
        mn.Setup(pop)
        ApplyMoveSampleMN(i,x,y,z,x+1,y,z,mn,moveSum)
        ApplyMoveSampleMN(i+1,x,y,z,x-1,y,z,mn,moveSum)
        ApplyMoveSampleMN(i+2,x,y,z,x,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+3,x,y,z,x,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+4,x,y,z,x,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+5,x,y,z,x,y,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+6,x,y,z,x+1,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+7,x,y,z,x+1,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+8,x,y,z,x+1,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+9,x,y,z,x+1,y,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+10,x,y,z,x-1,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+11,x,y,z,x-1,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+12,x,y,z,x-1,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+13,x,y,z,x-1,y,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+14,x,y,z,x,y+1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+15,x,y,z,x,y+1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+16,x,y,z,x,y-1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+17,x,y,z,x,y-1,z-1,mn,moveSum)
    }

    fun ApplyMoves26(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
        var i=iloc*(hoodSize)
        val moveSum=SumMoveProbs(iloc,hoodLen)
        if(moveSum==0.0) return
        val pop=mn.Binomial(Get(iloc),moveSum)
        if(pop==0) return
        mn.Setup(pop)
        ApplyMoveSampleMN(i,x,y,z,x+1,y,z,mn,moveSum)
        ApplyMoveSampleMN(i+1,x,y,z,x-1,y,z,mn,moveSum)
        ApplyMoveSampleMN(i+2,x,y,z,x,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+3,x,y,z,x,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+4,x,y,z,x,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+5,x,y,z,x,y,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+6,x,y,z,x+1,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+7,x,y,z,x+1,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+8,x,y,z,x+1,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+9,x,y,z,x+1,y,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+10,x,y,z,x-1,y+1,z,mn,moveSum)
        ApplyMoveSampleMN(i+11,x,y,z,x-1,y-1,z,mn,moveSum)
        ApplyMoveSampleMN(i+12,x,y,z,x-1,y,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+13,x,y,z,x-1,y,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+14,x,y,z,x,y+1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+15,x,y,z,x,y+1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+16,x,y,z,x,y-1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+17,x,y,z,x,y-1,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+18,x,y,z,x+1,y+1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+19,x,y,z,x+1,y+1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+20,x,y,z,x+1,y-1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+21,x,y,z,x+1,y-1,z-1,mn,moveSum)

        ApplyMoveSampleMN(i+22,x,y,z,x-1,y+1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+23,x,y,z,x-1,y+1,z-1,mn,moveSum)
        ApplyMoveSampleMN(i+24,x,y,z,x-1,y-1,z+1,mn,moveSum)
        ApplyMoveSampleMN(i+25,x,y,z,x-1,y-1,z-1,mn,moveSum)
    }
    fun ApplyMoves14(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
        var i=iloc*(hoodSize)
        val moveSum=SumMoveProbs(iloc,hoodLen)
        if(moveSum==0.0) return
        val pop=mn.Binomial(Get(iloc),moveSum)
        if(pop==0) return
            mn.Setup(pop)
            ApplyMoveSampleMN(i,x,y,z,x+1,y,z,mn,moveSum)
            ApplyMoveSampleMN(i+1,x,y,z,x-1,y,z,mn,moveSum)
            ApplyMoveSampleMN(i+2,x,y,z,x,y+1,z,mn,moveSum)
            ApplyMoveSampleMN(i+3,x,y,z,x,y-1,z,mn,moveSum)
            ApplyMoveSampleMN(i+4,x,y,z,x,y,z+1,mn,moveSum)
            ApplyMoveSampleMN(i+5,x,y,z,x,y,z-1,mn,moveSum)

            ApplyMoveSampleMN(i+6,x,y,z,x+1,y+1,z+1,mn,moveSum)
            ApplyMoveSampleMN(i+7,x,y,z,x+1,y+1,z-1,mn,moveSum)
            ApplyMoveSampleMN(i+8,x,y,z,x+1,y-1,z+1,mn,moveSum)
            ApplyMoveSampleMN(i+9,x,y,z,x+1,y-1,z-1,mn,moveSum)

            ApplyMoveSampleMN(i+10,x,y,z,x-1,y+1,z+1,mn,moveSum)
            ApplyMoveSampleMN(i+11,x,y,z,x-1,y+1,z-1,mn,moveSum)
            ApplyMoveSampleMN(i+12,x,y,z,x-1,y-1,z+1,mn,moveSum)
            ApplyMoveSampleMN(i+13,x,y,z,x-1,y-1,z-1,mn,moveSum)
    }

    fun SumMoveProbs(iloc:Int,len:Int):Double {
        var sum=0.0
        for(i in iloc*len until iloc*len+len){
            sum+=moveProbs[i]
        }
        if(sum>1.0) throw IllegalStateException("Sum of move probs > 1! : $sum")
        return sum
    }

    fun ApplyMoveSampleMN(i:Int,x:Int,y:Int,z:Int,x2:Int,y2:Int,z2:Int,mn:MultinomialCalc,moveSum:Double){
        if(moveProbs[i]>0&&mn.popRemaining>0){
            val movePop=mn.Sample(moveProbs[i]/moveSum)
            if(movePop>0) Move(x,y,z,x2,y2,z2,movePop)
        }
    }

//    private fun ApplyMove5(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc) {
//        val i=iloc*(hoodSize+1)
//        mn.Setup(Get(iloc))
//        var j=1
//        ApplyHood(GetMoveHood(i),x,y,z) {x2,y2,z2->
//            if(moveProbs[i+j]>0&&mn.popRemaining>0) {
//                val movePop=mn.Sample(moveProbs[i+j])
//                if(movePop>0) Move(x,y,z,x2,y2,z2,movePop)
//            }
//            j++
//        }
//    }

    private fun ApplyMove6(iloc:Int,x:Int,y:Int,z:Int,mn:MultinomialCalc){
        when(hoodSize) {
            6->ApplyMoves6(iloc,x,y,z,mn)
            8->ApplyMoves8(iloc,x,y,z,mn)
            14->ApplyMoves14(iloc,x,y,z,mn)
            18->ApplyMoves18(iloc,x,y,z,mn)
            26->ApplyMoves26(iloc,x,y,z,mn)
            else->throw IllegalArgumentException("ApplyMove6 can only handle neighborhoods of sizes 6,8, 18, and 26!")
        }
    }
    override fun SetVars(newVars:DoubleArray?) { vars=newVars }

    override fun GetVars()=vars
}




class PDE:VarSet,PDEGrid3D{
    val types:List<String>
    val mySet:PDESet
    val G:GenericPopModel
    constructor(xDim:Int,yDim:Int,zDim:Int,types:List<String>,inSet:PDE,maxDelta:Double=-1.0,G:GenericPopModel):super(xDim,yDim, zDim){
        this.types=types
        mySet=inSet.mySet
        mySet.AddPDE(this,maxDelta)
        this.G=G
    }
    constructor(xDim:Int,yDim:Int,zDim:Int,types:List<String>,maxSteps:Int,maxDelta:Double=-1.0,G:GenericPopModel):super(xDim,yDim, zDim){
        this.types=types
        mySet=PDESet(this,maxSteps,maxDelta)
        this.G=G
    }
    fun AddStepFn(Fn:()->Unit){
        assert(G.__stage<2)
        mySet.AddStepFn(Fn)
    }
    fun Var(index:Int):Double{
        return this.vars!![index]
    }

    private var vars:DoubleArray?=null
    override fun SetVars(newVars:DoubleArray?) {
        vars=newVars
    }
    override fun GetVars()=vars
    operator fun get(i: Int)= Get(i)

}

class FunctionCt(G:GenericPopModel,type:String,val CtFn:(p:PopGrid,i:Int)->Double):Grid3D{
    val myGrids=G.popLists[type]!!
    var cts:Grid3Ddouble=Grid3Ddouble(myGrids[0].xDim,myGrids[0].yDim,myGrids[0].zDim)
    var state:Int=-1
    private fun Update() {
        if(state!=myGrids[0].UpdateCt()) {
            state=myGrids[0].UpdateCt()
            cts.SetAll(0.0)
            for(g in myGrids) for(i in g) cts.Add(i,CtFn(g,i))
        }
    }


    fun Get(i:Int)=get(i)
    fun Get(x:Int,y:Int,z:Int)=get(I(x,y,z))
    operator fun get(i:Int):Double{
        Update()
        return cts.Get(i)
    }
    override fun Ydim()=myGrids[0].yDim
    override fun Length()=myGrids[0].length
    override fun IsWrapX()=false
    override fun IsWrapZ()=false
    override fun Xdim()=myGrids[0].xDim
    override fun Zdim()=myGrids[0].zDim
    override fun IsWrapY()=false
}

class TotalCt(val myGrids:List<PopGrid>):Grid3D{
    var cts:Grid3Dint?=if(myGrids.size>1)Grid3Dint(myGrids[0].xDim,myGrids[0].yDim,myGrids[0].zDim)else null
    var state:Int=-1
    private fun Update(){
        if(state!=myGrids[0].UpdateCt()) {
            state=myGrids[0].UpdateCt()
            cts?.let {
                it.SetAll(0)
                for(g in myGrids) for(i in g) it.Add(i,g[i])
            }
        }
    }

    fun Get(i:Int)=get(i)
    fun Get(x:Int,y:Int,z:Int)=get(I(x,y,z))
    operator fun get(i:Int):Int{
        Update()
        return cts?.Get(i)?:myGrids[0].Get(i)
    }
    override fun Ydim()=myGrids[0].yDim
    override fun Length()=myGrids[0].length
    override fun IsWrapX()=false
    override fun IsWrapZ()=false
    override fun Xdim()=myGrids[0].xDim
    override fun Zdim()=myGrids[0].zDim
    override fun IsWrapY()=false
}

//stages: pop and PDE add, mod add, stepping

