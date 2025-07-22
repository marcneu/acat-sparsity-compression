create_clock -period 2.000 -name clk_in -waveform {0.000 1.000} [get_ports {clock}]
set_property HD.CLK_SRC BUFGCTRL_X0Y0 [get_ports {clock}]
