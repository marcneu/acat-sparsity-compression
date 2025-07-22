import chisel3._
import chisel3.util._
import math.pow

class StreamCompaction[T <: Data](
    val gen    : T,
    val m      : Int,
    val length : Int
) extends Module {

    val address_width = log2Ceil(2*m+1)

    val in = IO(Flipped(Vec(2,Vec(m,DecoupledStream(gen,true,false,true,false)))))
    val out = IO(Vec(m,DecoupledStream(gen,true,false,true,false)))

    val prefetch_bits = Reg(Vec(2*m,gen))
    val prefetch_valid = Reg(Vec(2*m,Bool()))
    val prefetch_fire = Wire(Vec(2*m,Bool()))
    
    val prefix_in = Wire(Vec(2*m,UInt(1.W)))
    val prefix_sum = Reg(Vec(2*m,UInt(address_width.W)))
    
    val sel_forward = Wire(Vec(m,UInt(log2Ceil(2*m).W)))
    val crossbar_forward = Module(new Crossbar(gen,2*m,m))
    
    val pipelines = Seq.fill(m)(Module(new Queue(gen,length,true,true,false,true)))

    val next = Wire(Bool())
    val start = Wire(Bool()) //Better name: Active
    val last = Wire(Bool())

    start := in.flatten.map(_.valid).reduce(_ || _)
    last  := in.flatten.map(_.last.get).reduce(_ || _)
    next := RegNext(last && start) || RegNext(!start) //Indicates end of current transmission with possibility of a new transmission during the next cycle

    out.map(_.last.get := ShiftRegister(last && start,2))


    (in.flatten zip prefetch_bits zip prefetch_valid zip prefetch_fire).map {
        case(((port,bits),valid),fire) => { 
            bits := Mux(start && port.valid && port.keep.get.andR && port.ready,port.bits,bits)
            valid := start && port.valid && port.keep.get.andR && port.ready || valid && ~fire && ~next
            port.ready := ~valid || fire || next 
        }
    } 

    //when prefix sum is at most the input channel id, a valid bit field will be propagated
    //In addition output must be free
    (prefetch_fire zip prefetch_valid zip prefix_sum).map {
        case((result,valid),sum) => {
            result := valid && sum <= m.asUInt
        }
    }

    (crossbar_forward.in zip prefetch_bits) map {
        case(xbar,input) => {
            xbar := input
        }
    }

    (in.flatten zip prefetch_valid zip prefetch_fire zip prefix_in).map {
        case(((port,valid),fire),result) => {
            result := (start && (port.valid && port.keep.get.andR || valid && ~fire && ~next)).asUInt
        }
    }

    prefix_sum.zipWithIndex.map { 
        case (sum, i) => {
            sum := prefix_in.take(i+1).reduce(_ +& _)
        }
    }

    sel_forward.zipWithIndex.map {
        case(select,i) => {
            select := prefix_sum.indexWhere(_ === (i+1).U)
        }
    }
    
    (crossbar_forward.sel zip sel_forward).map {
        case(xbar_select,select) => {
            xbar_select := select
        }
    }

    (pipelines zip prefix_sum).zipWithIndex.map {
        case((pipeline,sum),i) => {
            pipeline.io.enq.valid := RegNext(prefix_sum.exists(_ === (i+1).U) && RegNext(start))
        }
    }

    (crossbar_forward.out zip pipelines).zipWithIndex.map {
        case((data,pipeline),i) => {
            pipeline.io.enq.bits := RegNext(data)
        }
    }

    pipelines.map(_.io.flush.get := ShiftRegister(last && start,2))

    (out zip pipelines).map {
        case(port,pipeline) => {
            port.valid         := ShiftRegister(start,2)
            port.keep.get      := Mux(pipeline.io.deq.valid, Fill(port.keep.get.getWidth,1.U) , Fill(port.keep.get.getWidth,0.U))
            port.bits          := pipeline.io.deq.bits
            pipeline.io.deq.ready := port.ready
        }
    }

}

class SparsityCompressor[T <: Data](
    val gen    : T,
    val n      : Int,
    val m      : Int,
    val length : Int
) extends Module {
    require(n > m)
    require(n % m == 0)
    require(m > 0)
    require(length > 1)
    val leafs = n / m

    val in = IO(Flipped(Vec(leafs,Vec(m,DecoupledStream(gen,true,false,true,false)))))
    val out = IO(Vec(m,DecoupledStream(gen,true,false,true,false)))

    if(leafs == 2) {
        val module = Module(new StreamCompaction(gen,m,length))
        module.in :<>= in 
        out :<>= module.out
    } else {
        val stages = log2Ceil(leafs)

        val tree = Seq.tabulate(stages)(s => {
            Seq.fill(pow(2,stages - 1 - s).toInt)(Module(new StreamCompaction(gen,m,length)))
        })

        in zip (tree(0).map(_.in).flatten) map { case(i,o) => o :<>= i}

        tree.sliding(2,1).foreach {
            _ match { 
                case Seq(first,second)  => {
                    first.grouped(2).toSeq zip second map {
                        case(producers,consumer) => {
                                (consumer.in.flatten zip producers.map(_.out).toSeq.flatten).map {
                                    case(a : DecoupledStream[T],b :DecoupledStream[T]) => {
                                        a :<>= b.buffer()
                                    }
                                }
                        }
                    }
                }
            }
        }      
        
        out :<>= tree.last.last.out
    }

}