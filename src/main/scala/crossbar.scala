import chisel3._
import chisel3.util._
import math.pow

class Crossbar[T <: Data](
    val gen     : T,
    inputs      : Int,
    outputs     : Int
) extends Module {

    val in = IO(Vec(inputs,Input(gen)))
    val out = IO(Vec(outputs,Output(gen)))
    val sel = IO(Input(Vec(outputs,UInt(log2Ceil(inputs).W))))

    out zip sel map {
        case(output, select) => {
            output := Mux1H(UIntToOH(select),in)
        }
    }
}