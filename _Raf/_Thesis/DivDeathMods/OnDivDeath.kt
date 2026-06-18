package _Raf._Thesis.DivDeathMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod

class OnDivDeath(G:NSCLC,val Action:()->Unit):NSCLCMod(G) {
    override fun StepDivDie() {
        Action()
    }
}