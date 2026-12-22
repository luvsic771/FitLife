package com.fitness.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.entity.BodyWeight;
import com.fitness.entity.TrainingRecord;
import com.fitness.entity.TrainingSession;
import com.fitness.mapper.BodyWeightMapper;
import com.fitness.mapper.TrainingRecordMapper;
import com.fitness.mapper.TrainingSessionMapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletResponse;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.List;

@RestController
@RequestMapping("/api/export")
public class ExportController {
    @Resource private TrainingSessionMapper sessionMapper;
    @Resource private TrainingRecordMapper recordMapper;
    @Resource private BodyWeightMapper bodyMapper;

    @GetMapping("/training-history")
    public void history(@RequestAttribute("currentUserId") Long userId, HttpServletResponse response) throws Exception {
        StringBuilder sb = new StringBuilder("\uFEFF来源,日期,会话/记录ID,状态,有效时长(秒),备注\n");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        for (TrainingSession s : sessionMapper.selectList(new QueryWrapper<TrainingSession>().eq("user_id", userId).orderByDesc("session_date"))) {
            sb.append("新会话,").append(f.format(s.getSessionDate())).append(',').append(s.getId()).append(',')
              .append(s.getStatus() == 1 ? "已完成" : s.getStatus() == 2 ? "已中断" : s.getStatus() == 3 ? "已暂停" : "进行中")
              .append(',').append(s.getDurationSeconds() == null ? "" : s.getDurationSeconds()).append(',')
              .append(csv(s.getNote())).append('\n');
        }
        for (TrainingRecord r : recordMapper.selectList(new QueryWrapper<TrainingRecord>().eq("user_id", userId).eq("source_type", 0))) {
            sb.append("旧兼容记录,").append(r.getRecordDate() == null ? "" : f.format(r.getRecordDate())).append(',').append(r.getId())
              .append(",原始记录,").append(r.getDurationSeconds() == null ? "" : r.getDurationSeconds()).append(',')
              .append(csv(r.getNote())).append('\n');
        }
        download(response, sb.toString(), "FitLife_训练历史.csv");
    }

    @GetMapping("/training-history/excel")
    public void historyExcel(@RequestAttribute("currentUserId") Long userId, HttpServletResponse response) throws Exception {
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet sheet = wb.createSheet("训练历史");
        String[] headers = {"来源", "日期", "会话/记录ID", "状态", "有效时长(秒)", "备注"};
        Row head = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) head.createCell(i).setCellValue(headers[i]);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        int row = 1;
        for (TrainingSession s : sessionMapper.selectList(new QueryWrapper<TrainingSession>().eq("user_id", userId).orderByDesc("session_date"))) {
            Row r = sheet.createRow(row++);
            r.createCell(0).setCellValue("新会话");
            r.createCell(1).setCellValue(f.format(s.getSessionDate()));
            r.createCell(2).setCellValue(String.valueOf(s.getId()));
            r.createCell(3).setCellValue(s.getStatus() == 1 ? "已完成" : s.getStatus() == 2 ? "已中断" : s.getStatus() == 3 ? "已暂停" : "进行中");
            r.createCell(4).setCellValue(s.getDurationSeconds() == null ? 0 : s.getDurationSeconds());
            r.createCell(5).setCellValue(s.getNote() == null ? "" : s.getNote());
        }
        for (TrainingRecord r0 : recordMapper.selectList(new QueryWrapper<TrainingRecord>().eq("user_id", userId).eq("source_type", 0))) {
            Row r = sheet.createRow(row++);
            r.createCell(0).setCellValue("旧兼容记录");
            r.createCell(1).setCellValue(r0.getRecordDate() == null ? "" : f.format(r0.getRecordDate()));
            r.createCell(2).setCellValue(String.valueOf(r0.getId()));
            r.createCell(3).setCellValue("原始记录");
            r.createCell(4).setCellValue(r0.getDurationSeconds() == null ? 0 : r0.getDurationSeconds());
            r.createCell(5).setCellValue(r0.getNote() == null ? "" : r0.getNote());
        }
        for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
        downloadExcel(response, wb, "FitLife_训练历史.xlsx");
    }

    @GetMapping("/training-statistics/excel")
    public void statisticsExcel(@RequestAttribute("currentUserId") Long userId, HttpServletResponse response) throws Exception {
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet sheet = wb.createSheet("训练统计");
        Row head = sheet.createRow(0);
        head.createCell(0).setCellValue("指标"); head.createCell(1).setCellValue("值"); head.createCell(2).setCellValue("口径");
        Long sessions = sessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("user_id", userId).eq("status", 1));
        Row r1 = sheet.createRow(1); r1.createCell(0).setCellValue("新会话完成次数"); r1.createCell(1).setCellValue(sessions == null ? 0 : sessions); r1.createCell(2).setCellValue("仅已完成会话");
        Long legacy = recordMapper.selectCount(new QueryWrapper<TrainingRecord>().eq("user_id", userId).eq("source_type", 0));
        Row r2 = sheet.createRow(2); r2.createCell(0).setCellValue("旧记录条数"); r2.createCell(1).setCellValue(legacy == null ? 0 : legacy); r2.createCell(2).setCellValue("仅原始条数，不推算训练量");
        sheet.autoSizeColumn(0); sheet.autoSizeColumn(1); sheet.autoSizeColumn(2);
        downloadExcel(response, wb, "FitLife_训练统计.xlsx");
    }

    @GetMapping("/body-weights/excel")
    public void weightsExcel(@RequestAttribute("currentUserId") Long userId, HttpServletResponse response) throws Exception {
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet sheet = wb.createSheet("体重记录");
        String[] headers = {"日期", "体重(kg)", "日期是否已知", "来源"};
        Row head = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) head.createCell(i).setCellValue(headers[i]);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        int row = 1;
        for (BodyWeight b : bodyMapper.selectList(new QueryWrapper<BodyWeight>().eq("user_id", userId).orderByDesc("id"))) {
            Row r = sheet.createRow(row++);
            r.createCell(0).setCellValue(b.getRecordDate() == null ? "日期未知" : f.format(b.getRecordDate()));
            r.createCell(1).setCellValue(b.getWeight() == null ? 0 : b.getWeight().doubleValue());
            r.createCell(2).setCellValue(b.getDateKnown() != null && b.getDateKnown() == 1 ? "是" : "否");
            r.createCell(3).setCellValue(b.getSource() != null && b.getSource() == 1 ? "迁移" : "用户录入");
        }
        for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
        downloadExcel(response, wb, "FitLife_体重记录.xlsx");
    }

    @GetMapping("/training-statistics")
    public void statistics(@RequestAttribute("currentUserId") Long userId, HttpServletResponse response) throws Exception {
        Long sessions = sessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("user_id", userId).eq("status", 1));
        StringBuilder sb = new StringBuilder("\uFEFF指标,值,口径\n");
        sb.append("新会话完成次数,").append(sessions == null ? 0 : sessions).append(",仅已完成会话\n");
        sb.append("旧记录条数,").append(recordMapper.selectCount(new QueryWrapper<TrainingRecord>().eq("user_id", userId).eq("source_type", 0))).append(",仅原始条数\n");
        download(response, sb.toString(), "FitLife_训练统计.csv");
    }

    @GetMapping("/body-weights")
    public void weights(@RequestAttribute("currentUserId") Long userId, HttpServletResponse response) throws Exception {
        StringBuilder sb = new StringBuilder("\uFEFF日期,体重(kg),日期是否已知,来源\n");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        for (BodyWeight b : bodyMapper.selectList(new QueryWrapper<BodyWeight>().eq("user_id", userId).orderByDesc("id"))) {
            sb.append(b.getRecordDate() == null ? "日期未知" : f.format(b.getRecordDate())).append(',')
              .append(b.getWeight()).append(',').append(b.getDateKnown() != null && b.getDateKnown() == 1 ? "是" : "否").append(',')
              .append(b.getSource() != null && b.getSource() == 1 ? "迁移" : "用户录入").append('\n');
        }
        download(response, sb.toString(), "FitLife_体重记录.csv");
    }

    private void downloadExcel(HttpServletResponse response, XSSFWorkbook wb, String filename) throws Exception {
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8.name()).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"export.xlsx\"; filename*=UTF-8''" + encoded);
        try { wb.write(response.getOutputStream()); response.flushBuffer(); } finally { wb.close(); }
    }

    private void download(HttpServletResponse response, String content, String filename) throws Exception {
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8.name()).replace("+", "%20");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"export.csv\"; filename*=UTF-8''" + encoded);
        response.getOutputStream().write(content.getBytes(StandardCharsets.UTF_8));
        response.flushBuffer();
    }
    private String csv(String s) { return s == null ? "" : s.replace(",", "，").replace("\n", " "); }
}
