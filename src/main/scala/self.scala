import chisel3._
import chisel3.util._

/**  Elastic Buffer for decoupled data transfer between producer and consumer.
  *
  * Based on the original design by Cortadella et al., this module implements a two-slot buffer
  * that decouples data flow using ready/valid handshaking, allowing for safe and efficient
  * communication between asynchronous or latency-insensitive modules.
  *
  * Optionally supports a flush mechanism to reset internal state.
  *
  * @param gen       Data type of the elements stored in the buffer.
  * @param hasFlush  Enables flush input to clear buffer state when true.
  * @tparam T        Type of the data being buffered (must extend Chisel `Data`).
  */
class ElasticBuffer[T <: Data](
    gen     : T,
    hasFlush: Boolean = false
) extends Module {
    override def desiredName = s"ElasticBuffer_${gen.getWidth}_${hasFlush}"

    val io = IO(new Bundle{
        val in = Flipped(DecoupledIO(gen))
        val out = DecoupledIO(gen)
        val flush = if (hasFlush) Some(Input(Bool())) else None
    })

    val valid_reg = RegInit(false.B)

    val flush = io.flush.getOrElse(false.B)
    val do_flush = RegInit(false.B)
    do_flush := flush

    val stop_in = Wire(Bool())
    val stall = Wire(Bool())

    val en_in = Wire(Bool())
    val en_out = Wire(Bool())
    val sel = Wire(Bool())

    val din = RegInit(0.U.asTypeOf(gen))
    val dout = RegInit(0.U.asTypeOf(gen))

    io.in.ready := ~stop_in || do_flush

    io.out.valid := valid_reg
    valid_reg := ((io.in.valid || stop_in) || stall)
    io.out.bits := dout

    stop_in := RegNext((io.in.valid || stop_in) && stall)
    stall := valid_reg && ~io.out.ready && ~do_flush

    en_in  := ~stop_in && stall
    en_out := ~stall || do_flush
    sel := stop_in && ~do_flush

    din  := Mux(en_in,io.in.bits,Mux(do_flush,0.U.asTypeOf(gen),din))
    dout := Mux(en_out,Mux(sel,din,io.in.bits),dout)
}

object ElasticBuffer {

    def apply[T <: Data](input : DecoupledIO[T]) = {
        val buffer = new ElasticBuffer(chiselTypeOf(input.bits),false)
        buffer.io.in :<>= input
        buffer.io.out
    }
}