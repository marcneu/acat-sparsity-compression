import chisel3._
import chisel3.util._

trait hasDone {
    val done = Output(Bool())
}

trait hasAddress {
    def addressWidth :Int
    val address = Output(UInt(addressWidth.W))
}
 
class DecoupledStream[T <: Data](
    private val gen: T,
    val hasLast     : Boolean,
    val hasStart    : Boolean,
    val keepWidth   : Option[Int],
    val strobeWidth : Option[Int],
) extends DecoupledIO(gen) {
    val hasKeep = keepWidth.isDefined
    val hasStrobe = strobeWidth.isDefined

    val last  = if(hasLast) Some(Output(Bool())) else None
    val keep  = if(hasKeep) Some(Output(UInt(keepWidth.get.W))) else None
    val strb  = if(hasStrobe) Some(Output(UInt(strobeWidth.get.W))) else None
    val start = if(hasStart) Some(Output(Bool())) else None

    def buffer(flush: Boolean = true) = {

        val in = Wire(new Bundle {
            val bits = gen.cloneType
            val last = if(hasLast) Some(Bool()) else None
            val keep = if(hasKeep) Some(UInt(keepWidth.get.W)) else None
            val strb = if(hasStrobe) Some(UInt(strobeWidth.get.W)) else None
        })

        val output = Wire(new DecoupledStream(gen,hasLast,hasStart,keepWidth,strobeWidth))

        in.bits := bits
        if(hasLast) in.last.get := last.get
        if(hasKeep) in.keep.get := keep.get
        if(hasStrobe) in.strb.get := strb.get

        val buffer = Module(new ElasticBuffer(chiselTypeOf(in),flush && hasLast))

        buffer.io.in.bits := in
        buffer.io.in.valid := valid
        ready := buffer.io.in.ready
        if(buffer.io.flush.isDefined) buffer.io.flush.get := last.get
        
        output.valid := buffer.io.out.valid
        buffer.io.out.ready := output.ready
        output.bits := buffer.io.out.bits.bits
        if(hasLast) output.last.get := RegNext(last.get)//buffer.io.out.bits.last.get - Always forward last signal
        if(hasKeep) output.keep.get := buffer.io.out.bits.keep.get
        if(hasStrobe) output.strb.get := buffer.io.out.bits.strb.get   

        output 
    }

    /** Generates an interface for reading data on this bus, without interfering with the handshake protocol.
      * Valid siganl of this interface is dependend on both valid and ready of the main connection, which 
      * gurantees by convention that a data element is only read once.
      */
    def monitor = {
        val output = Wire(ValidStream(gen,hasLast,hasStart,hasKeep,hasStrobe))

        output.bits := bits
        output.valid := valid && ready
        if(hasLast) output.last.get := last.get
        if(hasKeep) output.keep.get := keep.get
        if(hasStrobe) output.strb.get := strb.get    
    
        output
    }

    /** Generates a FIFO with a specified depth, connecting two modules.
      * FIFO adheres to ready-valid logic and forwards other adjacent signals (last,keep) and data signals.
      */
    def queue(depth : Int) = {

        val in = Wire(new Bundle {
            val bits = gen.cloneType
            val last = if(hasLast) Some(Bool()) else None
            val keep = if(hasKeep) Some(UInt(keepWidth.get.W)) else None
            val strb = if(hasStrobe) Some(UInt(strobeWidth.get.W)) else None
        })

        val output = Wire(new DecoupledStream(gen,hasLast,hasStart,keepWidth,strobeWidth))

        in.bits := bits
        if(hasLast) in.last.get := last.get
        if(hasKeep) in.keep.get := keep.get
        if(hasStrobe) in.strb.get := strb.get

        val queue = Module(new Queue(chiselTypeOf(in),depth))

        queue.io.enq.bits := in
        queue.io.enq.valid := valid
        ready := queue.io.enq.ready
        
        output.valid := queue.io.deq.valid
        queue.io.deq.ready := output.ready
        output.bits := queue.io.deq.bits.bits
        if(hasLast) output.last.get := queue.io.deq.bits.last.get
        if(hasKeep) output.keep.get := queue.io.deq.bits.keep.get
        if(hasStrobe) output.strb.get := queue.io.deq.bits.strb.get   

        output 
    }

}

object DecoupledStream {

    def apply[T <: Data](gen: T) = {
        new DecoupledStream(
            gen,
            true,
            false,
            None,
            None
        )
    }

    def apply[T <: Data](
        gen         : T, 
        hasLast     : Boolean,
        hasStart    : Boolean,
        hasKeep     : Boolean,
        hasStrobe   : Boolean) = {

        val bytes = 1 + ((gen.getWidth - 1) / 8) 

        new DecoupledStream(
            gen,
            hasLast,
            hasStart,
            if(hasKeep) Some(bytes) else None,
            if(hasStrobe) Some(bytes) else None
        )
    }
}




class ValidStream[T <: Data](
    private val gen : T,
    val hasLast     : Boolean,
    val hasStart    : Boolean,
    val keepWidth   : Option[Int],
    val strobeWidth : Option[Int],
)   extends Valid(gen)  {

    val hasKeep = keepWidth.isDefined
    val hasStrobe = strobeWidth.isDefined

    val last  = if(hasLast) Some(Output(Bool())) else None
    val keep  = if(hasKeep) Some(Output(UInt(keepWidth.get.W))) else None
    val strb  = if(hasStrobe) Some(Output(UInt(strobeWidth.get.W))) else None
    val start = if(hasStart) Some(Output(Bool())) else None

    def buffer = {
        
        val output = Wire(new ValidStream(gen,hasLast,hasStart,keepWidth,strobeWidth))

        if(hasLast) output.last.get := ShiftRegister(last.get,1)
        if(hasKeep) output.keep.get := ShiftRegister(keep.get,1)
        if(hasStrobe) output.strb.get := ShiftRegister(strb.get,1)
        output.bits := ShiftRegister(bits,1)
        output.valid := ShiftRegister(valid,1)

        output 
    }

} 


object ValidStream {

    def apply[T <: Data](gen: T) = {
        new ValidStream(
            gen,
            true,
            false,
            None,
            None
        )
    }

    def apply[T <: Data](
        gen         : T, 
        hasLast     : Boolean,
        hasStart    : Boolean,
        hasKeep     : Boolean,
        hasStrobe   : Boolean) = {

        val bytes = 1 + ((gen.getWidth - 1) / 8) 

        new ValidStream(
            gen,
            hasLast,
            hasStart,
            if(hasKeep) Some(bytes) else None,
            if(hasStrobe) Some(bytes) else None
        )
    }

}