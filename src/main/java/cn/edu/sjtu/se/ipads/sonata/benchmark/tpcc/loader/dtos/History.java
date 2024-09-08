package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import java.sql.Timestamp;

public record History(int h_c_id, int h_c_d_id, int h_c_w_id, int h_d_id, int h_w_id, Timestamp h_date, float h_amount,
                      String h_data) {
}
