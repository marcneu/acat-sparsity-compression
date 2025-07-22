import chisel3._
import _root_.circt.stage.ChiselStage

object SparsityCompressorStageApp extends App {
  ChiselStage.emitSystemVerilogFile(
      new SparsityCompressor(UInt(32.W),256,8,16),
      args = Array("--target-dir", "build/artefacts","--throw-on-first-error","--split-verilog"),
      firtoolOpts = Array("-disable-all-randomization","-strip-debug-info"))
}