package com.fitness.controller;

import com.fitness.dto.Result;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/templates") // 旧只读兼容接口，阶段1后由 /api/training-templates 取代
public class LegacyTrainingTemplateController {

    @GetMapping
    public Result<Object> list() {
        List<Map<String, Object>> templates = new ArrayList<>();
        
        // 模板 A：一周三练
        Map<String, Object> tpl3 = new HashMap<>();
        tpl3.put("id", "tpl-3day");
        tpl3.put("name", "一周三练");
        tpl3.put("daysPerWeek", 3);
        tpl3.put("goal", "全身均衡发展");
        tpl3.put("muscleGroups", Arrays.asList("胸部", "背部", "腿部", "肩部", "手臂"));
        tpl3.put("actionCount", 12);
        tpl3.put("description", "适合初学者，三天全身循环训练，时间充足恢复充分。");
        List<Map<String, Object>> days3 = new ArrayList<>();
        days3.add(createDay(1, "训练日 1：胸部+肩部+三头", Arrays.asList(
            createAction("平板卧推", "胸部", 3, 8),
            createAction("哑铃飞鸟", "胸部", 3, 10),
            createAction("哑铃肩推", "肩部", 3, 8),
            createAction("绳索下压", "三头", 3, 10)
        )));
        days3.add(createDay(2, "训练日 2：背部+二头", Arrays.asList(
            createAction("引体向上", "背部", 3, 6),
            createAction("杠铃划船", "背部", 3, 8),
            createAction("坐姿划船", "背部", 3, 10),
            createAction("哑铃弯举", "二头", 3, 10)
        )));
        days3.add(createDay(3, "训练日 3：腿部+核心", Arrays.asList(
            createAction("杠铃深蹲", "腿部", 4, 6),
            createAction("罗马尼亚硬拉", "腿部", 3, 8),
            createAction("腿屈伸", "腿部", 3, 12),
            createAction("平板支撑", "核心", 3, 40)
        )));
        tpl3.put("days", days3);
        templates.add(tpl3);

        // 模板 B：一周四练
        Map<String, Object> tpl4 = new HashMap<>();
        tpl4.put("id", "tpl-4day");
        tpl4.put("name", "一周四练");
        tpl4.put("daysPerWeek", 4);
        tpl4.put("goal", "上半身下半身分化");
        tpl4.put("muscleGroups", Arrays.asList("胸部", "背部", "肩部", "腿部", "手臂"));
        tpl4.put("actionCount", 14);
        tpl4.put("description", "适合中级训练者，注重各部位针对性训练。");
        List<Map<String, Object>> days4 = new ArrayList<>();
        days4.add(createDay(1, "训练日 1：胸部+三头", Arrays.asList(
            createAction("平板卧推", "胸部", 4, 6),
            createAction("上斜卧推", "胸部", 3, 8),
            createAction("绳索下压", "三头", 3, 10),
            createAction("绳索推下", "三头", 3, 12)
        )));
        days4.add(createDay(2, "训练日 2：背部+二头", Arrays.asList(
            createAction("引体向上", "背部", 4, 5),
            createAction("杠铃划船", "背部", 3, 8),
            createAction("单臂哑铃划船", "背部", 3, 10),
            createAction("哑铃弯举", "二头", 3, 10)
        )));
        days4.add(createDay(3, "训练日 3：肩部+核心", Arrays.asList(
            createAction("哑铃肩推", "肩部", 4, 6),
            createAction("哑铃侧平举", "肩部", 3, 12),
            createAction("面拉", "肩部", 3, 12),
            createAction("平板支撑", "核心", 4, 45)
        )));
        days4.add(createDay(4, "训练日 4：腿部", Arrays.asList(
            createAction("杠铃深蹲", "腿部", 4, 6),
            createAction("硬拉", "腿部", 3, 5),
            createAction("腿弯举", "腿部", 3, 10),
            createAction("腿屈伸", "腿部", 3, 12)
        )));
        tpl4.put("days", days4);
        templates.add(tpl4);

        // 模板 C：一周五练
        Map<String, Object> tpl5 = new HashMap<>();
        tpl5.put("id", "tpl-5day");
        tpl5.put("name", "一周五练");
        tpl5.put("daysPerWeek", 5);
        tpl5.put("goal", "针对性训练，最大化增长");
        tpl5.put("muscleGroups", Arrays.asList("胸部", "背部", "肩部", "腿部", "手臂"));
        tpl5.put("actionCount", 17);
        tpl5.put("description", "适合有一定训练经验者，部位分化更细致。");
        List<Map<String, Object>> days5 = new ArrayList<>();
        days5.add(createDay(1, "训练日 1：胸部", Arrays.asList(
            createAction("平板卧推", "胸部", 4, 6),
            createAction("上斜卧推", "胸部", 3, 8),
            createAction("下斜卧推", "胸部", 3, 8),
            createAction("哑铃飞鸟", "胸部", 3, 12)
        )));
        days5.add(createDay(2, "训练日 2：背部", Arrays.asList(
            createAction("硬拉", "背部", 3, 5),
            createAction("引体向上", "背部", 4, 5),
            createAction("杠铃划船", "背部", 3, 8),
            createAction("坐姿划船", "背部", 3, 10)
        )));
        days5.add(createDay(3, "训练日 3：肩部", Arrays.asList(
            createAction("哑铃肩推", "肩部", 4, 6),
            createAction("哑铃侧平举", "肩部", 4, 10),
            createAction("哑铃前平举", "肩部", 3, 10),
            createAction("面拉", "肩部", 3, 12)
        )));
        days5.add(createDay(4, "训练日 4：腿部", Arrays.asList(
            createAction("杠铃深蹲", "腿部", 4, 6),
            createAction("罗马尼亚硬拉", "腿部", 3, 8),
            createAction("腿屈伸", "腿部", 3, 12),
            createAction("腿弯举", "腿部", 3, 12)
        )));
        days5.add(createDay(5, "训练日 5：手臂+核心", Arrays.asList(
            createAction("哑铃弯举", "手臂", 3, 10),
            createAction("绳索下压", "手臂", 3, 10),
            createAction("锤式弯举", "手臂", 3, 10),
            createAction("平板支撑", "核心", 4, 50)
        )));
        tpl5.put("days", days5);
        templates.add(tpl5);

        return Result.success(templates);
    }

    @GetMapping("/{id}")
    public Result<Object> detail(@PathVariable String id) {
        Map<String, Object> template = new HashMap<>();
        if ("tpl-3day".equals(id)) {
            template.put("id", "tpl-3day");
            template.put("name", "一周三练");
            template.put("description", "适合初学者，三天全身循环训练，时间充足恢复充分。");
            List<Map<String, Object>> days = new ArrayList<>();
            days.add(createDay(1, "训练日 1：胸部+肩部+三头", Arrays.asList(
                createAction("平板卧推", "胸部", 3, 8),
                createAction("哑铃飞鸟", "胸部", 3, 10),
                createAction("哑铃肩推", "肩部", 3, 8),
                createAction("绳索下压", "三头", 3, 10)
            )));
            days.add(createDay(2, "训练日 2：背部+二头", Arrays.asList(
                createAction("引体向上", "背部", 3, 6),
                createAction("杠铃划船", "背部", 3, 8),
                createAction("坐姿划船", "背部", 3, 10),
                createAction("哑铃弯举", "二头", 3, 10)
            )));
            days.add(createDay(3, "训练日 3：腿部+核心", Arrays.asList(
                createAction("杠铃深蹲", "腿部", 4, 6),
                createAction("罗马尼亚硬拉", "腿部", 3, 8),
                createAction("腿屈伸", "腿部", 3, 12),
                createAction("平板支撑", "核心", 3, 40)
            )));
            template.put("days", days);
        } else if ("tpl-4day".equals(id)) {
            template.put("id", "tpl-4day");
            template.put("name", "一周四练");
            template.put("description", "适合中级训练者，注重各部位针对性训练。");
            List<Map<String, Object>> days = new ArrayList<>();
            days.add(createDay(1, "训练日 1：胸部+三头", Arrays.asList(
                createAction("平板卧推", "胸部", 4, 6),
                createAction("上斜卧推", "胸部", 3, 8),
                createAction("绳索下压", "三头", 3, 10),
                createAction("绳索推下", "三头", 3, 12)
            )));
            days.add(createDay(2, "训练日 2：背部+二头", Arrays.asList(
                createAction("引体向上", "背部", 4, 5),
                createAction("杠铃划船", "背部", 3, 8),
                createAction("单臂哑铃划船", "背部", 3, 10),
                createAction("哑铃弯举", "二头", 3, 10)
            )));
            days.add(createDay(3, "训练日 3：肩部+核心", Arrays.asList(
                createAction("哑铃肩推", "肩部", 4, 6),
                createAction("哑铃侧平举", "肩部", 3, 12),
                createAction("面拉", "肩部", 3, 12),
                createAction("平板支撑", "核心", 4, 45)
            )));
            days.add(createDay(4, "训练日 4：腿部", Arrays.asList(
                createAction("杠铃深蹲", "腿部", 4, 6),
                createAction("硬拉", "腿部", 3, 5),
                createAction("腿弯举", "腿部", 3, 10),
                createAction("腿屈伸", "腿部", 3, 12)
            )));
            template.put("days", days);
        } else if ("tpl-5day".equals(id)) {
            template.put("id", "tpl-5day");
            template.put("name", "一周五练");
            template.put("description", "适合有一定训练经验者，部位分化更细致。");
            List<Map<String, Object>> days = new ArrayList<>();
            days.add(createDay(1, "训练日 1：胸部", Arrays.asList(
                createAction("平板卧推", "胸部", 4, 6),
                createAction("上斜卧推", "胸部", 3, 8),
                createAction("下斜卧推", "胸部", 3, 8),
                createAction("哑铃飞鸟", "胸部", 3, 12)
            )));
            days.add(createDay(2, "训练日 2：背部", Arrays.asList(
                createAction("硬拉", "背部", 3, 5),
                createAction("引体向上", "背部", 4, 5),
                createAction("杠铃划船", "背部", 3, 8),
                createAction("坐姿划船", "背部", 3, 10)
            )));
            days.add(createDay(3, "训练日 3：肩部", Arrays.asList(
                createAction("哑铃肩推", "肩部", 4, 6),
                createAction("哑铃侧平举", "肩部", 4, 10),
                createAction("哑铃前平举", "肩部", 3, 10),
                createAction("面拉", "肩部", 3, 12)
            )));
            days.add(createDay(4, "训练日 4：腿部", Arrays.asList(
                createAction("杠铃深蹲", "腿部", 4, 6),
                createAction("罗马尼亚硬拉", "腿部", 3, 8),
                createAction("腿屈伸", "腿部", 3, 12),
                createAction("腿弯举", "腿部", 3, 12)
            )));
            days.add(createDay(5, "训练日 5：手臂+核心", Arrays.asList(
                createAction("哑铃弯举", "手臂", 3, 10),
                createAction("绳索下压", "手臂", 3, 10),
                createAction("锤式弯举", "手臂", 3, 10),
                createAction("平板支撑", "核心", 4, 50)
            )));
            template.put("days", days);
        }
        return Result.success(template);
    }

    private Map<String, Object> createDay(int day, String title, List<Map<String, Object>> actions) {
        Map<String, Object> d = new HashMap<>();
        d.put("day", day);
        d.put("title", title);
        d.put("actions", actions);
        return d;
    }

    private Map<String, Object> createAction(String name, String muscleGroup, int sets, int reps) {
        Map<String, Object> a = new HashMap<>();
        a.put("name", name);
        a.put("muscleGroup", muscleGroup);
        a.put("plannedSets", sets);
        a.put("plannedReps", reps);
        return a;
    }
}