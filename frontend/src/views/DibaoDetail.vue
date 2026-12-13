<template>
  <div class="dibao-detail">
    <!-- ========== 户级列表 ========== -->
    <div class="page-header">
      <h2>最低生活保障（按户）</h2>
      <div class="header-right">
        <el-input v-model="keyword" placeholder="户主姓名 / 身份证 / 证号" clearable
                  style="width:260px" @keyup.enter="onSearch" @clear="onSearch">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="status" placeholder="全部状态" clearable style="width:140px" @change="onSearch">
          <el-option label="正常" value="正常" />
          <el-option label="停保" value="停保" />
          <el-option label="审核中" value="审核中" />
        </el-select>
        <el-button type="primary" @click="onSearch">🔍 搜索</el-button>
        <el-button type="warning" plain :loading="exporting" @click="handleExport">📥 导出 Excel</el-button>
        <el-button type="success" @click="openAddWizard">➕ 新增低保户</el-button>
      </div>
    </div>

    <el-table :data="records" v-loading="loading" border stripe height="calc(100vh - 220px)">
      <el-table-column label="#" type="index" width="60" align="center" />
      <el-table-column label="户主姓名" prop="headName" width="100" />
      <el-table-column label="身份证号" prop="headIdCard" width="180">
        <template #default="{row}">{{ maskId(row.headIdCard) }}</template>
      </el-table-column>
      <el-table-column label="组别" prop="groupName" width="100" />
      <el-table-column label="证号" prop="dibaoNo" width="140" />
      <el-table-column label="类别" prop="dibaoType" width="90" />
      <el-table-column label="类型" prop="dibaoCategory" width="100" />
      <el-table-column label="状态" prop="dibaoStatus" width="80">
        <template #default="{row}">
          <el-tag :type="statusTag(row.dibaoStatus)" size="small">{{ row.dibaoStatus }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="家庭人数" prop="memberCount" width="80" align="center" />
      <el-table-column label="在保人数" width="80" align="center">
        <template #default="{row}">
          <span :class="row.activeMemberCount < row.memberCount ? 'active-less' : ''">{{ row.activeMemberCount ?? 0 }}</span>
        </template>
      </el-table-column>
      <el-table-column label="月金额合计(元)" prop="memberTotalAmount" width="130" align="right">
        <template #default="{row}">{{ row.memberTotalAmount || 0 }}</template>
      </el-table-column>
      <el-table-column label="申请理由" prop="applyReason" show-overflow-tooltip min-width="150" />
      <el-table-column label="操作" width="240" fixed="right" align="center">
        <template #default="{row}">
          <el-button type="info" link @click="openDetail(row, 'view')">👁️ 查看</el-button>
          <el-button type="primary" link @click="openDetail(row, 'edit')">✏️ 编辑</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination class="pager"
      v-model:current-page="page" v-model:page-size="size"
      :total="total" layout="total, sizes, prev, pager, next"
      @current-change="load" />

    <!-- ========== 一户详情 Dialog（Banner + Tab） ========== -->
    <el-dialog v-model="detailVisible" width="1100px" destroy-on-close class="detail-dialog">
      <template #header>
        <div class="detail-banner">
          <div class="db-avatar">{{ (detailData?.household?.headName||'?').charAt(0) }}</div>
          <div class="db-center">
            <div class="db-name-row">
              <span class="db-name">{{ detailData?.household?.headName || '-' }}</span>
              <el-tag :type="statusTag(detailData?.household?.dibaoStatus)" effect="dark">{{ detailData?.household?.dibaoStatus }}</el-tag>
              <el-tag v-if="!editMode" type="info" effect="plain" size="small">👁️ 只读查看</el-tag>
              <el-tag v-else type="success" effect="plain" size="small">✏️ 可编辑</el-tag>
              <el-tag size="small" effect="plain">{{ detailData?.household?.dibaoType }}</el-tag>
              <el-tag size="small" effect="plain">{{ detailData?.household?.dibaoCategory }}</el-tag>
            </div>
            <div class="db-meta">
              <code>{{ detailData?.household?.headIdCard }}</code>
              <span class="db-sep">·</span>
              <span>{{ detailData?.household?.groupName || '-' }}</span>
              <span class="db-sep">·</span>
              <span>{{ detailData?.household?.address || '' }}</span>
            </div>
          </div>
          <div class="db-stats">
            <div class="db-stat">
              <div class="db-stat-val">{{ detailData?.household?.memberCount || 0 }}</div>
              <div class="db-stat-label">家庭人数</div>
            </div>
            <div class="db-stat" :class="{'dim': (detailData?.household?.activeMemberCount||0) < (detailData?.household?.memberCount||0)}">
              <div class="db-stat-val">{{ detailData?.household?.activeMemberCount || 0 }}</div>
              <div class="db-stat-label">在保人数</div>
            </div>
            <div class="db-stat db-stat-amt">
              <div class="db-stat-val">¥{{ detailData?.household?.memberTotalAmount || 0 }}</div>
              <div class="db-stat-label">月金额合计</div>
            </div>
          </div>
        </div>
      </template>

      <el-tabs v-model="activeTab" class="detail-tabs">
        <!-- Tab 1: 户级信息（分组卡片化） -->
        <el-tab-pane name="household">
          <template #label>
            <el-icon style="margin-right: 4px;"><Document /></el-icon>户级信息
          </template>
          <el-form :model="householdForm" label-position="top" class="wiz-form" :disabled="!editMode">
        <div class="form-group-title"><el-icon style="margin-right: 4px; vertical-align: -2px;"><Place /></el-icon>户主与证号</div>
            <el-row :gutter="20">
              <el-col :span="6"><el-form-item label="户主姓名"><el-input v-model="householdForm.headName"/></el-form-item></el-col>
              <el-col :span="12"><el-form-item label="户主身份证"><el-input v-model="householdForm.headIdCard" disabled/></el-form-item></el-col>
              <el-col :span="6"><el-form-item label="组别"><el-input :model-value="detailData?.household?.groupName" disabled/></el-form-item></el-col>
            </el-row>

        <div class="form-group-title"><el-icon style="margin-right: 4px; vertical-align: -2px;"><Present /></el-icon>保障信息</div>
            <el-row :gutter="20">
              <el-col :span="8"><el-form-item label="低保证号"><el-input v-model="householdForm.dibaoNo" placeholder="证号"/></el-form-item></el-col>
              <el-col :span="6"><el-form-item label="类别"><el-select v-model="householdForm.dibaoType" style="width:100%"><el-option label="农村低保" value="农村低保"/><el-option label="城市低保" value="城市低保"/></el-select></el-form-item></el-col>
              <el-col :span="5"><el-form-item label="类型"><el-select v-model="householdForm.dibaoCategory" style="width:100%"><el-option label="整户保" value="整户保"/><el-option label="单人保" value="单人保"/><el-option label="低保边缘户" value="低保边缘户"/></el-select></el-form-item></el-col>
              <el-col :span="5"><el-form-item label="家庭人口"><el-input-number v-model="householdForm.householdSize" :min="1" style="width:100%"/></el-form-item></el-col>
            </el-row>

            <div class="form-group-title">🔹 状态与审批</div>
            <el-row :gutter="20">
              <el-col :span="5"><el-form-item label="状态 *"><el-select v-model="householdForm.dibaoStatus" style="width:100%"><el-option label="审核中" value="审核中"/><el-option label="正常" value="正常"/><el-option label="停保" value="停保"/><el-option label="不符合条件" value="不符合条件"/></el-select></el-form-item></el-col>
              <el-col :span="7"><el-form-item label="审批日期" :required="householdForm.dibaoStatus==='正常'"><el-date-picker v-model="householdForm.approvalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" placeholder="审核中可不填"/></el-form-item></el-col>
              <el-col :span="7"><el-form-item label="停保日期" :disabled="householdForm.dibaoStatus!=='停保'"><el-date-picker v-model="householdForm.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" placeholder="停保时填写"/></el-form-item></el-col>
              <el-col :span="5"><el-form-item label="月金额合计"><el-input :model-value="detailData?.household?.memberTotalAmount ?? 0" disabled/></el-form-item></el-col>
            </el-row>

            <div class="form-group-title">🔹 发放账户</div>
            <el-row :gutter="20">
              <el-col :span="8"><el-form-item label="发放方式"><el-input v-model="householdForm.paymentMethod" placeholder="银行代发"/></el-form-item></el-col>
              <el-col :span="8"><el-form-item label="开户银行"><el-input v-model="householdForm.bankName" placeholder="自动获取"/></el-form-item></el-col>
              <el-col :span="8"><el-form-item label="银行账号"><el-input v-model="householdForm.bankAccount" placeholder="自动获取"/></el-form-item></el-col>
            </el-row>

            <div class="form-group-title">🔹 帮扶责任人</div>
            <el-row :gutter="20">
              <el-col :span="12"><el-form-item label="姓名"><el-input v-model="householdForm.workerName"/></el-form-item></el-col>
              <el-col :span="12"><el-form-item label="联系电话"><el-input v-model="householdForm.workerPhone"/></el-form-item></el-col>
            </el-row>

            <div class="form-group-title">🔹 住址与申请理由</div>
            <el-row :gutter="20">
              <el-col :span="24"><el-form-item label="家庭住址"><el-input v-model="householdForm.address"/></el-form-item></el-col>
              <el-col :span="24"><el-form-item label="申请理由"><el-input v-model="householdForm.applyReason" type="textarea" :rows="3" placeholder="家庭困难原因、收入情况、负担说明..."/></el-form-item></el-col>
            </el-row>
          </el-form>

          <div class="detail-actions" v-if="editMode">
            <el-tooltip
              v-if="detailData?.household?.dibaoStatus === '正常'"
              content="户状态为「正常」（正在保障中），禁止删除！如需移除，请先停保。"
              placement="top"
            >
              <el-button type="danger" plain disabled>🗑️ 删除整户</el-button>
            </el-tooltip>
            <el-button
              v-else
              type="danger" plain
              @click="deleteCurrentHousehold"
            >🗑️ 删除整户</el-button>
            <el-button @click="saveHouseholdInfo">💾 保存户级信息</el-button>
          </div>
        </el-tab-pane>

        <!-- Tab 2: 成员（卡片网格 + 弹窗编辑） -->
        <el-tab-pane label="👨‍👩‍👧 成员" name="members">
          <div class="wiz-toolbar">
            <div class="wiz-toolbar-left">
              <el-button v-if="editMode" type="primary" @click="openHouseholdMemberEditor(null)">➕ 新增成员</el-button>
              <span v-else style="color:#9ca3af;font-size:13px">👁️ 查看模式，切换到编辑模式可修改成员</span>
            </div>
            <div class="wiz-toolbar-right">
              <el-tag effect="light" class="count-tag">共 {{ detailData?.members?.length || 0 }} 人</el-tag>
              <el-tag effect="light" type="success" class="count-tag">在保 {{ activeMembers?.length || 0 }} 人</el-tag>
            </div>
          </div>

          <div v-if="!detailData?.members?.length" style="text-align:center;padding:40px;color:#9ca3af">
            暂无成员，点「新增成员」添加
          </div>
          <div v-else class="member-grid">
            <div v-for="(m, idx) in detailData.members" :key="idx" class="member-card" :class="{'mc-inactive': !isActive(m)}">
              <div class="mc-avatar" :class="{'mc-avatar-off': !isActive(m)}">{{ (m.householdName||'?').charAt(0) }}</div>
              <div class="mc-body">
                <div class="mc-name">{{ m.householdName || '未填写' }}</div>
                <div class="mc-id">{{ m.idCard }}</div>
                <div class="mc-tags">
                  <el-tag size="small" type="info">{{ m.relationToHead || '—' }}</el-tag>
                  <el-tag size="small" :type="statusTag(m.dibaoStatus)">{{ m.dibaoStatus || '—' }}</el-tag>
                </div>
              </div>
              <div class="mc-right">
                <div class="mc-amount" v-if="isActive(m)">¥ {{ m.monthlyAmount || 0 }}</div>
                <div class="mc-amount mc-amount-off" v-else>—</div>
                <div class="mc-actions" v-if="editMode">
                  <el-button link size="small" @click="openHouseholdMemberEditor(idx)">编辑</el-button>
                  <el-button link size="small" type="danger" @click="confirmRemoveHouseholdMember(idx)">删除</el-button>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <!-- Tab 3: 抚养人 -->
        <el-tab-pane label="🤝 抚养人" name="dependents">
          <div class="wiz-toolbar">
            <div class="wiz-toolbar-left">
              <el-button v-if="editMode" type="primary" @click="openDependentEdit(null)">➕ 新增抚养人</el-button>
              <span v-else style="color:#9ca3af;font-size:13px">👁️ 查看模式，切换到编辑模式可添加/修改抚养人</span>
            </div>
            <div class="wiz-toolbar-right">
              <el-tag effect="light" class="count-tag">共 {{ detailData?.dependents?.length || 0 }} 人</el-tag>
            </div>
          </div>
          <el-table :data="detailData?.dependents || []" height="320" stripe empty-text="暂无抚养人">
            <el-table-column label="姓名" prop="name" width="110" />
            <el-table-column label="身份证号" width="180">
              <template #default="{row}"><code>{{ row.idCard || '-' }}</code></template>
            </el-table-column>
            <el-table-column label="与户主关系" prop="relation" width="120">
              <template #default="{row}"><el-tag size="small" type="info">{{ row.relation }}</el-tag></template>
            </el-table-column>
            <el-table-column label="家庭情况" prop="familyInfo" show-overflow-tooltip min-width="220" />
            <el-table-column label="备注" prop="remark" show-overflow-tooltip min-width="140" />
            <el-table-column v-if="editMode" label="操作" width="130" align="center" fixed="right">
              <template #default="{row}">
                <el-button link @click="openDependentEdit(row)">编辑</el-button>
                <el-button link type="danger" @click="deleteDep(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 4: 电费号 -->
        <el-tab-pane label="⚡ 电费号" name="electric">
          <div v-if="detailData?.electric" class="electric-card">
            <div class="ec-title">⚡ 已登记电费号</div>
            <div class="confirm-grid" style="grid-template-columns:1fr 1fr">
              <div class="confirm-row"><span>户主姓名</span><b>{{ detailData.electric.ownerName }}</b></div>
              <div class="confirm-row"><span>户主身份证</span><code>{{ detailData.electric.ownerIdCard || '-' }}</code></div>
              <div class="confirm-row"><span>电费户号</span><b>{{ detailData.electric.electricNo }}</b></div>
              <div class="confirm-row"><span>备注</span>{{ detailData.electric.remark || '-' }}</div>
            </div>
            <div v-if="editMode" style="margin-top:14px;display:flex;gap:8px">
              <el-button @click="openElectricEdit()">✏️ 修改</el-button>
              <el-button type="danger" plain @click="deleteElectricInfo">🗑️ 删除</el-button>
            </div>
          </div>
          <div v-else-if="!detailData?.electric" style="text-align:center;padding:40px;color:#9ca3af">
            尚未登记电费号
            <el-button v-if="editMode" link type="primary" @click="openElectricEdit()">点此新增 →</el-button>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-dialog>

    <!-- 详情-成员编辑弹窗 -->
    <el-dialog v-model="householdMemberEditorVisible" width="480px"
              :title="editingHouseholdMemberIdx===null ? '➕ 新增成员' : '✏️ 编辑成员'" destroy-on-close>
      <el-form :model="householdMemberForm" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="姓名 *"><el-input v-model="householdMemberForm.householdName"/></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="身份证号 *"><el-input v-model="householdMemberForm.idCard"/></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="与户主关系"><el-select v-model="householdMemberForm.relationToHead" style="width:100%"><el-option label="户主" value="户主"/><el-option label="配偶" value="配偶"/><el-option label="子女" value="子女"/><el-option label="父母" value="父母"/><el-option label="兄弟姐妹" value="兄弟姐妹"/><el-option label="其他" value="其他"/></el-select></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="保障类型"><el-select v-model="householdMemberForm.dibaoCategory" style="width:100%"><el-option label="整户保" value="整户保"/><el-option label="单人保" value="单人保"/><el-option label="低保边缘户" value="低保边缘户"/></el-select></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="保障状态"><el-select v-model="householdMemberForm.dibaoStatus" style="width:100%"><el-option label="正常" value="正常"/><el-option label="审核中" value="审核中"/><el-option label="停保" value="停保"/><el-option label="不符合条件" value="不符合条件"/></el-select></el-form-item></el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="月金额(元)"><el-input-number v-model="householdMemberForm.monthlyAmount" :min="0" :precision="2" :controls="false" style="width:100%"/></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="备注"><el-input v-model="householdMemberForm.remark"/></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="householdMemberEditorVisible=false">取消</el-button>
        <el-button type="primary" @click="saveHouseholdMember">保存</el-button>
      </template>
    </el-dialog>

    <!-- 电费号编辑弹窗 -->
    <el-dialog v-model="electricEditorVisible" width="480px" title="⚡ 电费号" destroy-on-close>
      <el-form :model="electricForm" label-position="top">
        <el-form-item label="电费户主姓名 *"><el-input v-model="electricForm.ownerName" placeholder="必填"/></el-form-item>
        <el-form-item label="电费户主身份证"><el-input v-model="electricForm.ownerIdCard" placeholder="可选"/></el-form-item>
        <el-form-item label="电费户号 *"><el-input v-model="electricForm.electricNo" placeholder="必填"/></el-form-item>
        <el-form-item label="备注"><el-input v-model="electricForm.remark" type="textarea" :rows="2"/></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="electricEditorVisible=false">取消</el-button>
        <el-button type="primary" @click="saveElectricInfo">💾 保存</el-button>
      </template>
    </el-dialog>

    <!-- ========== 抚养人编辑子 Dialog ========== -->
    <el-dialog v-model="depEditVisible" width="480px" :title="editingDep ? '编辑抚养人' : '新增抚养人'" destroy-on-close>
      <el-form :model="depForm" label-width="110px">
        <el-form-item label="姓名"><el-input v-model="depForm.name" /></el-form-item>
        <el-form-item label="身份证号"><el-input v-model="depForm.idCard" /></el-form-item>
        <el-form-item label="与户主关系">
          <el-select v-model="depForm.relation" style="width:100%">
            <el-option label="子女" value="子女"/>
            <el-option label="儿媳" value="儿媳"/>
            <el-option label="女婿" value="女婿"/>
            <el-option label="兄弟姐妹" value="兄弟姐妹"/>
            <el-option label="其他亲属" value="其他亲属"/>
            <el-option label="非亲属" value="非亲属"/>
          </el-select>
        </el-form-item>
        <el-form-item label="家庭情况">
          <el-input v-model="depForm.familyInfo" type="textarea" :rows="3" placeholder="工作、收入、自身负担等" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="depForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="depEditVisible=false">取消</el-button>
        <el-button type="primary" @click="saveDependentInfo">保存</el-button>
      </template>
    </el-dialog>

    <!-- ========== 新增低保户 Wizard（4 步 → 统一提交） ========== -->
    <el-dialog v-model="addWizardVisible" width="960px" destroy-on-close class="dibao-wiz-dialog">
      <template #header>
        <div class="wiz-header">
          <div class="wiz-title">🏠 新增低保户</div>
          <div class="wiz-sub">按户创建，事务保证：户级信息 + 成员数据一起写入或一起回滚</div>
        </div>
      </template>

      <div class="wiz-steps">
        <div v-for="(s, i) in wizSteps" :key="i"
             class="wiz-step" :class="{ active: addStep === i+1, done: addStep > i+1 }">
          <div class="wiz-step-num">
            <span v-if="addStep > i+1">✓</span>
            <span v-else>{{ i + 1 }}</span>
          </div>
          <div class="wiz-step-info">
            <div class="wiz-step-title">{{ s.title }}</div>
            <div class="wiz-step-desc">{{ s.desc }}</div>
          </div>
          <div v-if="i < wizSteps.length - 1" class="wiz-step-line" />
        </div>
      </div>

      <!-- Step ① 搜户主 -->
      <div v-if="addStep === 1" class="wiz-panel">
        <div class="wiz-panel-title">🔎 选择户主</div>
        <div class="wiz-search-bar">
          <el-input v-model="headKeyword" placeholder="输入户主姓名或 18 位身份证号搜索户籍档案" clearable size="large"
                    @keyup.enter="searchHead" @clear="headSearchResult=[]">
            <template #prefix><el-icon :size="18"><Search /></el-icon></template>
          </el-input>
          <el-button type="primary" size="large" @click="searchHead">搜索</el-button>
        </div>
        <el-table :data="headSearchResult" height="340" stripe empty-text="请输入关键词搜索户籍档案里的户主">
          <el-table-column label="姓名" prop="name" width="100" />
          <el-table-column label="身份证号" prop="idCard" width="180">
            <template #default="{row}"><code>{{ maskId(row.idCard) }}</code></template>
          </el-table-column>
          <el-table-column label="性别" prop="gender" width="70" align="center">
            <template #default="{row}"><el-tag size="small" :type="row.gender==='男'?'primary':'danger'">{{ row.gender }}</el-tag></template>
          </el-table-column>
          <el-table-column label="年龄" width="70" align="center">
            <template #default="{row}">{{ calcAge(row.birthDate) }}</template>
          </el-table-column>
          <el-table-column label="组别" prop="group" width="120" />
          <el-table-column label="户号" prop="householdNo" width="140" />
          <el-table-column label="住址" prop="address" show-overflow-tooltip min-width="180" />
          <el-table-column label="操作" width="100" align="center" fixed="right">
            <template #default="{row}">
              <el-button type="primary" @click="pickHead(row)">选择</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <!-- Step ② 户级信息（分组卡片） -->
      <div v-if="addStep === 2" class="wiz-panel">
        <div class="head-card">
          <div class="head-avatar">{{ addHead.name?.charAt(0) }}</div>
          <div class="head-info">
            <div class="head-name">{{ addHead.name }}</div>
            <div class="head-meta">
              <code>{{ addHead.idCard }}</code>
              <el-tag size="small">{{ addHead.gender }} · {{ calcAge(addHead.birthDate) }} 岁</el-tag>
              <el-tag size="small" type="info">{{ addHead.group || '-' }}</el-tag>
            </div>
          </div>
          <el-button link @click="addStep = 1"><el-icon style="margin-right: 3px;"><Refresh /></el-icon>重新选择</el-button>
        </div>

        <div class="wiz-panel-title"><el-icon style="margin-right: 4px; vertical-align: -2px;"><Document /></el-icon>户级信息</div>
        <el-form :model="addForm" label-position="top" class="wiz-form">
          <div class="form-group-title">🔹 保障信息</div>
          <el-row :gutter="20">
            <el-col :span="6"><el-form-item label="低保证号"><el-input v-model="addForm.dibaoNo" placeholder="可选" /></el-form-item></el-col>
            <el-col :span="6"><el-form-item label="类别"><el-select v-model="addForm.dibaoType" style="width:100%"><el-option label="农村低保" value="农村低保"/><el-option label="城市低保" value="城市低保"/></el-select></el-form-item></el-col>
            <el-col :span="6"><el-form-item label="类型"><el-select v-model="addForm.dibaoCategory" style="width:100%"><el-option label="整户保" value="整户保"/><el-option label="单人保" value="单人保"/><el-option label="低保边缘户" value="低保边缘户"/></el-select></el-form-item></el-col>
            <el-col :span="6"><el-form-item label="家庭人口数"><el-input-number v-model="addForm.householdSize" :min="1" style="width:100%"/></el-form-item></el-col>
          </el-row>

          <div class="form-group-title">🔹 状态与审批</div>
          <el-row :gutter="20">
            <el-col :span="8"><el-form-item label="状态"><el-select v-model="addForm.dibaoStatus" style="width:100%"><el-option label="审核中" value="审核中"/><el-option label="正常" value="正常"/><el-option label="不符合条件" value="不符合条件"/></el-select></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="审批日期"><el-date-picker v-model="addForm.approvalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" placeholder="审核中可不填"/></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="发放方式"><el-input v-model="addForm.paymentMethod" placeholder="银行代发"/></el-form-item></el-col>
          </el-row>

          <div class="form-group-title">🔹 发放账户</div>
          <el-row :gutter="20">
            <el-col :span="12"><el-form-item label="开户银行"><el-input v-model="addForm.bankName" placeholder="自动从金融账号获取"/></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="银行账号"><el-input v-model="addForm.bankAccount" placeholder="自动从金融账号获取"/></el-form-item></el-col>
          </el-row>

          <div class="form-group-title">🔹 其他</div>
          <el-row :gutter="20">
            <el-col :span="24"><el-form-item label="家庭住址"><el-input v-model="addForm.address" disabled/></el-form-item></el-col>
            <el-col :span="24"><el-form-item label="申请理由 *"><el-input v-model="addForm.applyReason" type="textarea" :rows="3" placeholder="必填：家庭困难原因、收入情况、负担说明..."/></el-form-item></el-col>
          </el-row>
        </el-form>
      </div>

      <!-- Step ③ 成员录入（卡片网格 + 弹窗编辑） -->
      <div v-if="addStep === 3" class="wiz-panel">
        <div class="wiz-panel-title">👥 成员录入</div>
        <div class="wiz-sub-title">户主 <b>{{ addHead.name }}</b> 已自动加入 · 所有成员提交后统一为「审核中」，审批通过后自动变「正常」</div>

        <div class="wiz-toolbar">
          <div class="wiz-toolbar-left">
            <el-button type="primary" @click="openMemberEditor(null)">➕ 添加成员</el-button>
            <el-button @click="openImportPreview" :disabled="!addHead?.idCard">🏠 从户籍档案导入同户</el-button>
          </div>
          <div class="wiz-toolbar-right">
            <el-tag effect="light" class="count-tag">共 {{ addMembers.length }} 人</el-tag>
          </div>
        </div>

        <div class="member-grid">
          <div v-for="(m, idx) in addMembers" :key="idx" class="member-card">
            <div class="mc-avatar">{{ (m.householdName||'?').charAt(0) }}</div>
            <div class="mc-body">
              <div class="mc-name">{{ m.householdName || '未填写' }}</div>
              <div class="mc-id">{{ m.idCard || '—' }}</div>
              <div class="mc-tags">
                <el-tag size="small" type="info">{{ m.relationToHead || '—' }}</el-tag>
                <el-tag size="small" :type="memberCategoryTag(m.dibaoCategory)">{{ m.dibaoCategory || '—' }}</el-tag>
              </div>
            </div>
            <div class="mc-right">
              <div class="mc-amount">¥ {{ m.monthlyAmount || 0 }}</div>
              <div class="mc-actions">
                <el-button link size="small" @click="openMemberEditor(idx)">编辑</el-button>
                <el-button link size="small" type="danger" @click="confirmRemoveMember(idx)">删除</el-button>
              </div>
            </div>
          </div>

          <!-- 占位：添加更多 -->
          <div class="member-add-card" @click="openMemberEditor(null)">
            <div class="mc-add-icon">＋</div>
            <div class="mc-add-text">添加成员</div>
          </div>
        </div>
      </div>

      <!-- 成员编辑弹窗 -->
      <el-dialog v-model="memberEditorVisible" width="480px" :title="editingMemberIdx===null ? '➕ 新增成员' : '✏️ 编辑成员'" destroy-on-close>
        <el-form :model="memberForm" label-position="top">
          <el-row :gutter="16">
            <el-col :span="12"><el-form-item label="姓名 *"><el-input v-model="memberForm.householdName" placeholder="必填"/></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="身份证号 *"><el-input v-model="memberForm.idCard" placeholder="18 位"/></el-form-item></el-col>
          </el-row>
          <el-row :gutter="16">
            <el-col :span="12"><el-form-item label="与户主关系"><el-select v-model="memberForm.relationToHead" style="width:100%"><el-option label="户主" value="户主"/><el-option label="配偶" value="配偶"/><el-option label="子女" value="子女"/><el-option label="父母" value="父母"/><el-option label="兄弟姐妹" value="兄弟姐妹"/><el-option label="其他" value="其他"/></el-select></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="保障类型"><el-select v-model="memberForm.dibaoCategory" style="width:100%"><el-option label="整户保" value="整户保"/><el-option label="单人保" value="单人保"/><el-option label="低保边缘户" value="低保边缘户"/></el-select></el-form-item></el-col>
          </el-row>
          <el-form-item label="月金额(元)"><el-input-number v-model="memberForm.monthlyAmount" :min="0" :precision="2" :controls="false" style="width:100%" placeholder="0.00"/></el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="memberEditorVisible=false">取消</el-button>
          <el-button type="primary" @click="saveMemberFromEditor">确定</el-button>
        </template>
      </el-dialog>

      <!-- 户籍导入预览弹窗 -->
      <el-dialog v-model="importPreviewVisible" width="680px" title="🏠 从户籍档案导入同户成员" destroy-on-close>
        <div v-if="importPreviewLoading" style="text-align:center;padding:30px"><el-icon class="is-loading" :size="28"><Loading /></el-icon> 正在搜索户籍档案...</div>
        <div v-else-if="importPreviewList.length === 0" style="text-align:center;padding:30px;color:#9ca3af">户籍档案里该户没有其他成员可导入</div>
        <div v-else>
          <div style="margin-bottom:12px;color:#6b7280;font-size:13px">勾选需要导入的成员：</div>
          <el-checkbox-group v-model="importPreviewChecked">
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px">
              <div v-for="(p, i) in importPreviewList" :key="i" class="import-preview-item">
                <el-checkbox :value="p.idCard" :label="p.idCard">
                  <span class="ipi-name">{{ p.name }}</span>
                  <span class="ipi-relation">({{ p.relation || '—' }})</span>
                </el-checkbox>
                <div class="ipi-id">{{ p.idCard }}</div>
              </div>
            </div>
          </el-checkbox-group>
        </div>
        <template #footer>
          <el-button @click="importPreviewVisible=false">取消</el-button>
          <el-button type="primary" :disabled="importPreviewChecked.length===0" @click="confirmImportMembers">导入 {{ importPreviewChecked.length }} 人</el-button>
        </template>
      </el-dialog>

      <!-- Step ④ 确认预览 -->
      <div v-if="addStep === 4">
        <el-alert type="info" show-icon :closable="false" style="margin-bottom:14px">
          确认信息无误后点击底部「✅ 统一提交」，户级信息和 {{ addMembers.length }} 条成员将<strong>一起写入</strong>（事务保证，中途失败自动回滚）
        </el-alert>
        <el-descriptions :column="2" border size="small" title="户级信息" style="margin-bottom:16px">
          <el-descriptions-item label="户主">{{ addHead.name }}（{{ addHead.groupName }}）</el-descriptions-item>
          <el-descriptions-item label="低保证号">{{ addForm.dibaoNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="类别">{{ addForm.dibaoType }}</el-descriptions-item>
          <el-descriptions-item label="类型">{{ addForm.dibaoCategory }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ addForm.dibaoStatus }}</el-descriptions-item>
          <el-descriptions-item label="人口数">{{ addForm.householdSize }}</el-descriptions-item>
          <el-descriptions-item label="发放方式">{{ addForm.paymentMethod }}</el-descriptions-item>
          <el-descriptions-item label="审批日期">{{ addForm.approvalDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="银行">{{ addForm.bankName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="账号">{{ addForm.bankAccount || '-' }}</el-descriptions-item>
          <el-descriptions-item label="住址" :span="2">{{ addForm.address }}</el-descriptions-item>
          <el-descriptions-item label="申请理由" :span="2">{{ addForm.applyReason }}</el-descriptions-item>
        </el-descriptions>
        <div>
          <b>成员（{{ addMembers.length }} 人，提交后统一为「审核中」）：</b>
          <el-table :data="addMembers" border size="small" style="margin-top:8px">
            <el-table-column label="姓名" prop="householdName" width="100" />
            <el-table-column label="身份证号" prop="idCard" width="180" />
            <el-table-column label="与户主关系" prop="relationToHead" width="110" />
            <el-table-column label="保障类型" prop="dibaoCategory" width="110" />
            <el-table-column label="月金额" prop="monthlyAmount" width="100" align="right">
              <template #default="{row}">{{ row.monthlyAmount || 0 }} 元</template>
            </el-table-column>
            <el-table-column label="提交后状态" width="100" align="center">
              <el-tag type="warning" size="small">⏳ 审核中</el-tag>
            </el-table-column>
          </el-table>
        </div>
      </div>

      <template #footer>
        <el-button @click="addWizardVisible=false">取消</el-button>
        <el-button v-if="addStep>1 && addStep<4" @click="addStep--">← 上一步</el-button>
        <el-button v-if="addStep<3 && addStep>1" type="primary" @click="validateHouseholdAndNext">下一步 →</el-button>
        <el-button v-if="addStep===3" type="primary" @click="validateMemberAndNext">下一步 → 确认</el-button>
        <el-button v-if="addStep===4" type="success" :loading="submitting" @click="submitBatch">✅ 统一提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Loading, Document, Present, Refresh, Place } from '@element-plus/icons-vue'
import {
  listHouseholds, getFullHousehold, saveHousehold, deleteHousehold,
  addDependent, updateDependent, deleteDependent,
  saveElectric, deleteElectric, batchCreate, getFinancialByCard,
  exportHouseholds
} from '../api/dibaoHousehold'
import { searchHousehold } from '../api/household'

// ========== 列表 ==========
const loading = ref(false)
const keyword = ref('')
const status = ref('')
const page = ref(1)
const size = ref(20)
const total = ref(0)
const records = ref([])

const load = async () => {
  loading.value = true
  try {
    const r = await listHouseholds({ keyword: keyword.value, status: status.value, page: page.value, size: size.value })
    if (r.success) {
      records.value = r.data?.records || []
      total.value = r.data?.total || 0
    }
  } finally { loading.value = false }
}
const onSearch = () => { page.value = 1; load() }

// ========== 导出 Excel ==========
const exporting = ref(false)
const handleExport = async () => {
  if (exporting.value) return
  try {
    exporting.value = true
    const blob = await exportHouseholds(keyword.value || undefined, status.value || undefined)
    // 从响应头取文件名（后端已经 URL 编码），或用默认名
    const contentDisposition = blob?.headers?.['content-disposition'] || ''
    let filename = '低保户信息.xlsx'
    const match = contentDisposition.match(/filename\*?=(?:UTF-8'')?"?([^"]+)"?/i)
    if (match) {
      try { filename = decodeURIComponent(match[1]) } catch { filename = match[1] }
    }
    const url = URL.createObjectURL(blob.data || blob)
    const a = document.createElement('a')
    a.href = url; a.download = filename; a.click()
    URL.revokeObjectURL(url)
    ElMessage.success('✅ 导出成功')
  } catch (e) {
    console.error(e)
    ElMessage.error('导出失败：' + (e?.message || '未知错误'))
  } finally {
    exporting.value = false
  }
}

// ========== 详情 Dialog ==========
const detailVisible = ref(false)
const editMode = ref(true)    // true=可编辑, false=只读查看
const detailData = ref(null)      // { household, members, dependents, electric }
const activeTab = ref('household')
const editingHeadIdCard = ref('') // 记住当前详情页的户主身份证，便于后续刷新

// 详情 Dialog 标题（保留原功能，避免模板引用丢失）
const detailTitle = computed(() =>
  detailData.value?.household?.headName
    ? `🏠 低保户：${detailData.value.household.headName}`
    : '一户完整信息'
)

// 在保成员 computed（用于 Tab 2 展示筛选）
const activeMembers = computed(() =>
  (detailData.value?.members || []).filter(m => isActive(m))
)

// 加载一户完整详情（抽成独立方法，成员/电费/抚养人编辑后复用）
const loadDetail = async (headIdCard) => {
  const card = headIdCard || editingHeadIdCard.value
  if (!card) return ElMessage.error('缺少户主身份证，无法加载详情')
  const r = await getFullHousehold(card)
  if (r.success) {
    detailData.value = r.data
    Object.assign(householdForm, r.data.household || {})
    if (r.data.electric) Object.assign(electricForm, r.data.electric)
    else Object.assign(electricForm, { ownerName:'', ownerIdCard:'', electricNo:'', remark:'' })
  }
}

const openDetail = async (row, mode = 'edit') => {
  activeTab.value = 'household'
  editMode.value = (mode === 'edit')
  detailVisible.value = true
  editingHeadIdCard.value = row.headIdCard
  await loadDetail(row.headIdCard)
}

// ========== 户级信息编辑 ==========
const householdForm = reactive({})

// ========== 详情页-成员编辑弹窗 ==========
const householdMemberEditorVisible = ref(false)
const editingHouseholdMemberIdx = ref(null)
const householdMemberForm = reactive({
  householdName:'', idCard:'', relationToHead:'',
  dibaoCategory:'', dibaoStatus:'审核中', monthlyAmount:0, remark:''
})

// 详情页-成员弹窗：打开新增/编辑
const openHouseholdMemberEditor = (idx) => {
  editingHouseholdMemberIdx.value = idx
  if (idx === null) {
    Object.assign(householdMemberForm, {
      householdName:'', idCard:'', relationToHead:'',
      dibaoCategory: detailData.value?.household?.dibaoCategory || '整户保',
      dibaoStatus:'审核中', monthlyAmount:0, remark:''
    })
  } else {
    const m = detailData.value.members[idx]
    Object.assign(householdMemberForm, { ...m })
  }
  householdMemberEditorVisible.value = true
}

// 详情页-成员弹窗：保存（调后端 batchCreate 的成员 update 或新增）
const saveHouseholdMember = async () => {
  if (!householdMemberForm.householdName?.trim()) return ElMessage.warning('姓名不能为空')
  if (!householdMemberForm.idCard?.trim()) return ElMessage.warning('身份证号不能为空')

  const headIdCard = detailData.value.household.headIdCard
  const payload = {
    headIdCard,
    householdName: householdMemberForm.householdName.trim(),
    idCard: householdMemberForm.idCard.trim(),
    relationToHead: householdMemberForm.relationToHead || '',
    dibaoCategory: householdMemberForm.dibaoCategory || '整户保',
    dibaoStatus: householdMemberForm.dibaoStatus || '审核中',
    monthlyAmount: householdMemberForm.monthlyAmount || 0,
    remark: householdMemberForm.remark || ''
  }

  // 走 batchCreate 接口（后端已有 upsert 逻辑）
  const r = await batchCreate({ household: null, members: [payload], skipSync: false })
  if (r.success) {
    ElMessage.success('保存成功')
    householdMemberEditorVisible.value = false
    loadDetail()
  } else {
    ElMessage.error(r.message || '保存失败')
  }
}

// 详情页-删除成员
const confirmRemoveHouseholdMember = (idx) => {
  const m = detailData.value?.members?.[idx]
  if (!m) return
  ElMessageBox.confirm(`确定移除成员「${m.householdName}」吗？`, '移除成员', { type:'warning' })
    .then(async () => {
      // 调后端按身份证删除 dibao_info 记录
      const r = await batchCreate({ household: null, removeMemberCards: [m.idCard] })
      if (r.success) { ElMessage.success('已移除'); loadDetail() }
      else ElMessage.error(r.message || '移除失败')
    }).catch(() => {})
}
const saveHouseholdInfo = async () => {
  if (!householdForm.headName) return ElMessage.warning('户主姓名不能为空')

  // ★ 核心校验：状态改为"正常"前，审批日期必须填！（前端拦一道，后端还有一道）
  const newStatus = householdForm.dibaoStatus
  const oldStatus = detailData.value?.household?.dibaoStatus
  if (newStatus === '正常' && oldStatus !== '正常') {
    if (!householdForm.approvalDate) {
      return ElMessage.warning('⚠️ 审批日期不能为空！请先填写审批日期后再将状态改为正常')
    }
  }

  const r = await saveHousehold(householdForm)
  if (r.success) {
    ElMessage.success('保存成功')
    // 刷新详情数据
    await loadDetail()
    load()
  } else {
    ElMessage.error(r.message || '保存失败')
  }
}

// 🆕 删除整户（测试数据清理 + 误删回滚）
const deleteCurrentHousehold = async () => {
  const hid = householdForm.householdId
  const headName = householdForm.headName
  const status = householdForm.dibaoStatus
  if (!hid) return ElMessage.warning('户 ID 不存在')
  // 🛡️ 前端前置拦截：正在保的户禁止删（跟后端双保险）
  if (status === '正常') {
    return ElMessage.error(
      '户「' + headName + '」当前状态为【正常】（正在保障中），禁止删除！'
    )
  }
  try {
    await ElMessageBox.confirm(
      `确定删除低保户「${headName}」？<br/><span style="color:#e11d48;font-size:12px">⚠️ 将级联删除：dibao_info 所有成员 + 抚养人 + 电费号，不可恢复！</span>`,
      '🗑️ 危险操作',
      { type: 'error', confirmButtonText: '确认删除', cancelButtonText: '取消', dangerouslyUseHTMLString: true }
    )
  } catch { return }
  const r = await deleteHousehold(hid)
  if (r.success) {
    ElMessage.success('已删除整户')
    detailVisible.value = false
    load()
  } else {
    ElMessage.error(r.message || '删除失败')
  }
}

// ========== 通用工具：身份证简易校验（前端用，后端 IdCardAgeUtil 已覆盖） ==========
const validateIdCardSimple = (card) => {
  if (!card) return { ok: false, msg: '身份证号不能为空' }
  const s = card.trim()
  if (s.length !== 15 && s.length !== 18) return { ok: false, msg: '身份证号应为 15 或 18 位' }
  // 18 位必须全数字（最后一位可以 X/x）
  if (s.length === 18) {
    const head17 = s.substring(0, 17)
    if (!/^\d{17}$/.test(head17)) return { ok: false, msg: '身份证号前 17 位必须是数字' }
    const last = s[17].toUpperCase()
    if (last !== 'X' && !/^\d$/.test(last)) return { ok: false, msg: '身份证号最后一位不合法' }
  } else {
    if (!/^\d{15}$/.test(s)) return { ok: false, msg: '身份证号 15 位必须全是数字' }
  }
  // 生日校验（简单检查月 1-12、日 1-31）
  let y, m, d
  try {
    if (s.length === 18) { y = parseInt(s.substring(6, 10)); m = parseInt(s.substring(10, 12)); d = parseInt(s.substring(12, 14)) }
    else { y = 1900 + parseInt(s.substring(6, 8)); m = parseInt(s.substring(8, 10)); d = parseInt(s.substring(10, 12)) }
  } catch { return { ok: false, msg: '身份证号出生日期解析失败' } }
  if (m < 1 || m > 12) return { ok: false, msg: '身份证号出生月份不合法（' + m + ' 月）' }
  if (d < 1 || d > 31) return { ok: false, msg: '身份证号出生日期不合法（' + d + ' 日）' }
  return { ok: true }
}

// ========== 抚养人编辑 ==========
const depEditVisible = ref(false)
const editingDep = ref(null)      // null = 新增
const depForm = reactive({})
const openDependentEdit = (row) => {
  editingDep.value = row
  if (row) Object.assign(depForm, row)
  else Object.assign(depForm, { name:'', idCard:'', relation:'', familyInfo:'', remark:'' })
  depEditVisible.value = true
}
const saveDependentInfo = async () => {
  if (!depForm.name || !depForm.name.trim()) return ElMessage.warning('⚠️ 姓名不能为空')
  if (!depForm.idCard || !depForm.idCard.trim()) return ElMessage.warning('⚠️ 身份证号不能为空')
  const card = depForm.idCard.trim()
  // 身份证格式校验（15 或 18 位，简单生日合法性）
  const valid = validateIdCardSimple(card)
  if (!valid.ok) return ElMessage.warning('⚠️ ' + valid.msg)
  // 身份证不能跟户主重复
  const headCard = detailData.value?.household?.headIdCard
  if (headCard && card === headCard) return ElMessage.warning('⚠️ 抚养人身份证号不能跟户主相同')
  const hid = detailData.value.household.householdId
  let r
  if (editingDep.value) {
    r = await updateDependent(editingDep.value.id, depForm)
  } else {
    r = await addDependent(hid, depForm)
  }
  if (r.success) {
    ElMessage.success('保存成功')
    depEditVisible.value = false
    await loadDetail()
  } else {
    ElMessage.error(r.message || '保存失败')
  }
}
const deleteDep = async (row) => {
  try { await ElMessageBox.confirm(`确定删除抚养人「${row.name}」吗？`, '确认', { type:'warning' }) }
  catch { return }
  const r = await deleteDependent(row.id)
  if (r.success) {
    ElMessage.success('已删除')
    await loadDetail()
  }
}

// ========== 电费号 ==========
const electricEditorVisible = ref(false)
const electricForm = reactive({ ownerName:'', ownerIdCard:'', electricNo:'', remark:'' })

// 电费号：打开编辑弹窗（预填现有数据或空）
const openElectricEdit = () => {
  const e = detailData.value?.electric
  if (e) Object.assign(electricForm, { ...e })
  else Object.assign(electricForm, { ownerName:'', ownerIdCard:'', electricNo:'', remark:'' })
  electricEditorVisible.value = true
}

//电费号：保存（复用原 saveElectricInfo 逻辑，但弹窗前先关）
const saveElectricInfo = async () => {
  if (!electricForm.ownerName) return ElMessage.warning('电费户主姓名不能为空')
  if (!electricForm.electricNo) return ElMessage.warning('电费户号不能为空')
  const hid = detailData.value.household.householdId
  const payload = { ownerName: electricForm.ownerName, ownerIdCard: electricForm.ownerIdCard, electricNo: electricForm.electricNo, remark: electricForm.remark }
  const r = await saveElectric(hid, payload)
  if (r.success) {
    ElMessage.success('保存成功')
    electricEditorVisible.value = false
    loadDetail()
  } else ElMessage.error(r.message || '保存失败')
}

const deleteElectricInfo = async () => {
  try { await ElMessageBox.confirm('确定删除该户电费号？', '确认', { type:'warning' }) }
  catch { return }
  const r = await deleteElectric(detailData.value.electric.id)
  if (r.success) {
    ElMessage.success('已删除')
    await loadDetail()
    Object.assign(electricForm, { ownerName:'', ownerIdCard:'', electricNo:'', remark:'' })
  }
}

// ========== 工具 ==========
const maskId = (id) => id ? id.replace(/^(.{6})\d{8}(.{4})$/, '$1********$2') : '-'
// 判断成员是否在保（排除停保/暂停/边缘户）
const isActive = (row) => {
  if (!row) return false
  const status = row.dibaoStatus || ''
  const cat = row.dibaoCategory || ''
  if (status.includes('停') || status.includes('暂停')) return false
  if (cat.includes('边缘')) return false
  return true
}
const statusTag = (s) => {
  if (!s) return 'info'
  if (s.includes('停')) return 'danger'
  if (s.includes('审核')) return 'warning'
  return 'success'
}

// ========== 新增低保户 Wizard（四步 → 统一提交） ==========
const wizSteps = [
  { title: '选户主',   desc: '从户籍档案中选择户主' },
  { title: '户级信息', desc: '填写保障信息和审批状态' },
  { title: '成员录入', desc: '添加家庭成员名单' },
  { title: '确认提交', desc: '核对信息，事务写入' }
]
const addWizardVisible = ref(false)
const addStep = ref(1)
const submitting = ref(false)
const headKeyword = ref('')
const headSearchResult = ref([])
const addHead = ref(null)
const addForm = reactive({
  dibaoNo: '', dibaoType: '农村低保', dibaoCategory: '整户保',
  dibaoStatus: '审核中', approvalDate: '',
  paymentMethod: '银行代发', householdSize: 1,
  bankName: '', bankAccount: '', address: '', applyReason: ''
})
const addMembers = ref([])  // 临时成员数组（还没写库）

const openAddWizard = () => {
  addStep.value = 1
  headKeyword.value = ''
  headSearchResult.value = []
  addHead.value = null
  addMembers.value = []
  Object.assign(addForm, {
    dibaoNo: '', dibaoType: '农村低保', dibaoCategory: '整户保',
    dibaoStatus: '审核中', approvalDate: '',
    paymentMethod: '银行代发', householdSize: 1,
    bankName: '', bankAccount: '', address: '', applyReason: ''
  })
  addWizardVisible.value = true
}

const searchHead = async () => {
  if (!headKeyword.value) return ElMessage.warning('请输入姓名或身份证号')
  const r = await searchHousehold({ keyword: headKeyword.value, pageSize: 20 })
  if (r.data) headSearchResult.value = r.data.records || r.data || []
}

const pickHead = async (row) => {
  addHead.value = row
  addForm.address = row.address || ''

  // ★ 自动把户主作为第一位成员加入（保证成员里一定有户主本人）
  addMembers.value = [{
    householdName: row.name,
    idCard: row.idCard,
    relationToHead: '户主',
    dibaoCategory: addForm.dibaoCategory,
    dibaoStatus: '审核中',
    monthlyAmount: 0
  }]

  // 🆕 自动从金融账号表拉取开户银行和账号
  try {
    const r = await getFinancialByCard(row.idCard)
    const list = r.data || []
    if (list.length > 0) {
      // 取第一个有效账户（优先 accountStatus=正常）
      const acct = list.find(a => a.accountStatus === '正常') || list[0]
      addForm.bankName = acct.bankName || ''
      addForm.bankAccount = acct.bankAccount || ''
      if (addForm.bankAccount) {
        ElMessage.info(`已自动填充银行账号：${acct.bankName} ${maskId(acct.bankAccount)}`)
      }
    }
  } catch (e) {
    // 金融账号没数据不阻断，让用户手动填
  }

  addStep.value = 2
}

const calcAge = (birthDate) => {
  if (!birthDate) return '-'
  const b = new Date(birthDate)
  const now = new Date()
  let age = now.getFullYear() - b.getFullYear()
  if (now.getMonth() < b.getMonth() || (now.getMonth() === b.getMonth() && now.getDate() < b.getDate())) age--
  return age >= 0 ? age : '-'
}

const validateHouseholdAndNext = () => {
  if (!addForm.applyReason) return ElMessage.warning('申请理由必填')
  if (addForm.householdSize < 1) return ElMessage.warning('家庭人口数至少 1')
  addStep.value = 3
}

// ========== 成员编辑弹窗 ==========
const memberEditorVisible = ref(false)
const editingMemberIdx = ref(null)   // null=新增, 数字=编辑
const memberForm = reactive({
  householdName: '', idCard: '', relationToHead: '',
  dibaoCategory: '', monthlyAmount: 0
})

// ========== 户籍导入预览 ==========
const importPreviewVisible = ref(false)
const importPreviewLoading = ref(false)
const importPreviewList = ref([])
const importPreviewChecked = ref([])

// 打开新增/编辑弹窗
const openMemberEditor = (idx) => {
  editingMemberIdx.value = idx
  if (idx === null) {
    // 新增：默认继承户级类型和户主信息（可改）
    Object.assign(memberForm, {
      householdName: '', idCard: '',
      relationToHead: '',
      dibaoCategory: addForm.dibaoCategory,
      monthlyAmount: 0
    })
  } else {
    const m = addMembers.value[idx]
    Object.assign(memberForm, { ...m })
  }
  memberEditorVisible.value = true
}

// 弹窗里点"确定"保存
const saveMemberFromEditor = () => {
  if (!memberForm.householdName?.trim()) return ElMessage.warning('姓名不能为空')
  if (!memberForm.idCard?.trim()) return ElMessage.warning('身份证号不能为空')

  const item = {
    householdName: memberForm.householdName.trim(),
    idCard: memberForm.idCard.trim(),
    relationToHead: memberForm.relationToHead || '',
    dibaoCategory: memberForm.dibaoCategory || addForm.dibaoCategory,
    dibaoStatus: '审核中',
    monthlyAmount: memberForm.monthlyAmount || 0
  }

  if (editingMemberIdx.value === null) {
    addMembers.value.push(item)
  } else {
    addMembers.value.splice(editingMemberIdx.value, 1, item)
  }
  memberEditorVisible.value = false
}

// 删除成员（二次确认）
const confirmRemoveMember = (idx) => {
  const name = addMembers.value[idx]?.householdName || '该成员'
  ElMessageBox.confirm(`确定从名单中移除「${name}」吗？`, '移除成员', { type: 'warning' })
    .then(() => { addMembers.value.splice(idx, 1); ElMessage.success('已移除') })
    .catch(() => {})
}

// 打开户籍导入预览
const openImportPreview = async () => {
  if (!addHead.value?.idCard) return
  importPreviewVisible.value = true
  importPreviewLoading.value = true
  importPreviewList.value = []
  importPreviewChecked.value = []
  try {
    const r = await searchHousehold({ keyword: addHead.value.idCard, mode: 'household', size: 50 })
    const all = r.data?.data || r.data?.records || r.data || []
    // 过滤掉已在名单里的
    const existingCards = new Set(addMembers.value.map(m => m.idCard))
    importPreviewList.value = all
      .filter(p => p.idCard && !existingCards.has(p.idCard) && p.idCard !== addHead.value.idCard)
      .map(p => ({ idCard: p.idCard, name: p.name, relation: p.relation || '' }))
  } catch (e) {
    ElMessage.error('搜索户籍档案失败')
  } finally {
    importPreviewLoading.value = false
  }
}

// 确认导入勾选的成员
const confirmImportMembers = () => {
  const checked = importPreviewList.value.filter(p => importPreviewChecked.value.includes(p.idCard))
  checked.forEach(p => {
    addMembers.value.push({
      householdName: p.name,
      idCard: p.idCard,
      relationToHead: p.relation || '',
      dibaoCategory: addForm.dibaoCategory,
      dibaoStatus: '审核中',
      monthlyAmount: 0
    })
  })
  ElMessage.success(`已导入 ${checked.length} 人`)
  importPreviewVisible.value = false
}

// 根据保障类型返回 tag 颜色
const memberCategoryTag = (cat) => {
  if (!cat) return 'info'
  if (cat.includes('边缘')) return 'warning'
  if (cat.includes('单人')) return 'success'
  return 'primary'
}

const validateMemberAndNext = () => {
  if (!addMembers.value.length) return ElMessage.warning('至少添加 1 个成员')
  for (let i = 0; i < addMembers.value.length; i++) {
    const m = addMembers.value[i]
    if (!m.householdName || !m.idCard) return ElMessage.warning(`第 ${i+1} 行：姓名/身份证必填`)
  }
  addStep.value = 4
}

// ✅ 统一提交（一个事务 household + dibao_info，成员状态统一审核中）
const submitBatch = async () => {
  submitting.value = true
  try {
    const household = {
      headIdCard: addHead.value.idCard,
      headName: addHead.value.name,
      ...addForm
    }
    const members = addMembers.value.map(m => ({
      householdName: m.householdName,
      idCard: m.idCard,
      relationToHead: m.relationToHead,
      dibaoCategory: m.dibaoCategory,
      monthlyAmount: m.monthlyAmount || 0,
      annualAmount: (m.monthlyAmount || 0) * 12
    }))
    const r = await batchCreate(household, members)
    if (r.success) {
      ElMessage.success(`✅ 已创建「${r.data.headName}」低保户，${addMembers.value.length} 人待审批`)
      addWizardVisible.value = false
      load()
    } else {
      ElMessage.error(r.message || '创建失败')
    }
  } finally { submitting.value = false }
}

onMounted(load)
</script>

<style scoped>
.dibao-detail { padding: 16px; }
.page-header { display:flex; justify-content:space-between; align-items:center; margin-bottom:16px; }
.page-header h2 { margin:0; font-size:20px; }
.header-right { display:flex; gap:8px; }
.pager { margin-top:12px; justify-content:flex-end; display:flex; }
.active-less { color:#f56c6c; font-weight:600; }
.muted { color:#999; font-size:12px; }

/* ========== Wizard 样式 ========== */
.dibao-wiz-dialog :deep(.el-dialog__header) { padding:0; margin:0; }
.dibao-wiz-dialog :deep(.el-dialog__body)  { padding:0 24px 0; }
.dibao-wiz-dialog :deep(.el-dialog__footer) { padding:16px 24px; border-top:1px solid #f0f0f0; }

.wiz-header { padding:18px 24px; background:linear-gradient(135deg,#6366f1 0%,#8b5cf6 100%); color:#fff; border-radius:0 0 12px 12px; }
.wiz-title { font-size:18px; font-weight:600; }
.wiz-sub   { font-size:12px; opacity:.85; margin-top:2px; }

.wiz-steps { display:flex; align-items:flex-start; padding:20px 8px 16px; margin-top:4px; }
.wiz-step  { display:flex; align-items:flex-start; flex:1; position:relative; }
.wiz-step-num { width:32px; height:32px; border-radius:50%; background:#e5e7eb; color:#9ca3af; display:flex; align-items:center; justify-content:center; font-weight:600; font-size:14px; flex-shrink:0; transition:all .2s; }
.wiz-step.active .wiz-step-num { background:linear-gradient(135deg,#6366f1,#8b5cf6); color:#fff; box-shadow:0 4px 12px rgba(99,102,241,.35); }
.wiz-step.done   .wiz-step-num { background:#10b981; color:#fff; }
.wiz-step-info { margin-left:10px; min-width:0; }
.wiz-step-title { font-weight:600; font-size:14px; color:#374151; }
.wiz-step.active .wiz-step-title { color:#6366f1; }
.wiz-step.done   .wiz-step-title { color:#10b981; }
.wiz-step-desc { font-size:11px; color:#9ca3af; margin-top:2px; line-height:1.3; }
.wiz-step-line { position:absolute; top:16px; left:calc(100% - 8px); right:-24px; height:2px; background:#e5e7eb; }
.wiz-step.done .wiz-step-line { background:#10b981; }

.wiz-panel { padding:4px 4px 20px; }
.wiz-panel-title { font-size:16px; font-weight:600; color:#1f2937; margin-bottom:4px; }
.wiz-sub-title { font-size:12px; color:#9ca3af; margin-bottom:16px; }

.wiz-search-bar { display:flex; gap:10px; margin-bottom:14px; }
.wiz-search-bar .el-input { flex:1; }

.head-card { display:flex; align-items:center; gap:14px; background:linear-gradient(135deg,#f5f3ff,#ede9fe); border:1px solid #ddd6fe; border-radius:12px; padding:14px 18px; margin-bottom:20px; }
.head-avatar { width:46px; height:46px; border-radius:50%; background:linear-gradient(135deg,#6366f1,#8b5cf6); color:#fff; font-size:20px; font-weight:700; display:flex; align-items:center; justify-content:center; }
.head-info { flex:1; }
.head-name { font-size:16px; font-weight:600; color:#1f2937; }
.head-meta { margin-top:4px; display:flex; gap:8px; flex-wrap:wrap; align-items:center; font-size:12px; color:#6b7280; }
.head-meta code { background:#fff; padding:1px 8px; border-radius:4px; font-size:11px; color:#4b5563; }

.wiz-form { padding:0 4px; }
.form-group-title { font-size:13px; font-weight:600; color:#6366f1; margin:18px 0 10px; padding-left:8px; border-left:3px solid #8b5cf6; }

.wiz-toolbar { display:flex; justify-content:space-between; align-items:center; margin-bottom:12px; }
.wiz-toolbar-left { display:flex; gap:8px; }
.count-tag { font-weight:600; }

.confirm-grid { display:grid; grid-template-columns:1fr 1fr; gap:16px; }
.confirm-card { background:#fafafa; border:1px solid #f0f0f0; border-radius:12px; padding:16px 18px; }
.confirm-card-head { font-size:15px; font-weight:600; color:#1f2937; padding-bottom:10px; border-bottom:1px dashed #e5e7eb; margin-bottom:10px; }
.confirm-row { display:flex; font-size:13px; padding:6px 0; border-bottom:1px dashed #f3f4f6; }
.confirm-row:last-child { border-bottom:none; }
.confirm-row span { width:80px; flex-shrink:0; color:#9ca3af; font-size:12px; }
.confirm-row b { color:#1f2937; }
.confirm-row code { background:#f3f4f6; padding:0 6px; border-radius:4px; font-size:11px; }
.confirm-addr, .confirm-reason { color:#4b5563; line-height:1.5; }

.wiz-footer { display:flex; justify-content:space-between; align-items:center; }
.wiz-footer-right { display:flex; gap:8px; }

code { font-family:ui-monospace,Menlo,monospace; }

/* ========== 详情 Dialog Banner ========== */
.detail-dialog :deep(.el-dialog__header) { padding:0; margin:0; }
.detail-dialog :deep(.el-dialog__body) { padding:0; }
.detail-dialog :deep(.el-dialog__footer) { padding:16px 24px; border-top:1px solid #f0f0f0; }

.detail-banner {
  background:linear-gradient(135deg,#6366f1 0%,#8b5cf6 100%); color:#fff;
  padding:20px 28px; display:flex; align-items:center; gap:20px;
}
.db-avatar { width:56px; height:56px; border-radius:50%; background:rgba(255,255,255,.2);
  display:flex; align-items:center; justify-content:center; font-size:24px; font-weight:700; flex-shrink:0; }
.db-center { flex:1; min-width:0; }
.db-name-row { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.db-name { font-size:22px; font-weight:700; letter-spacing:1px; }
.db-meta { margin-top:6px; font-size:13px; opacity:.9; display:flex; align-items:center; gap:6px; flex-wrap:wrap; }
.db-meta code { background:rgba(255,255,255,.15); padding:1px 8px; border-radius:4px; color:#fff; }
.db-sep { opacity:.5; }

.db-stats { display:flex; gap:4px; flex-shrink:0; }
.db-stat { text-align:center; padding:8px 18px; background:rgba(255,255,255,.15); border-radius:10px; }
.db-stat.dim .db-stat-val { color:#fecaca; }
.db-stat-val { font-size:20px; font-weight:700; }
.db-stat-label { font-size:11px; opacity:.85; margin-top:2px; }

/* ========== 详情 Tabs ========== */
.detail-tabs { padding:4px 24px 20px; }
.detail-tabs :deep(.el-tabs__header) { margin-bottom:16px; }
.detail-tabs :deep(.el-tabs__item) { height:40px; line-height:40px; font-weight:600; }
.detail-tabs :deep(.el-tabs__item.is-active) { color:#6366f1; }
.detail-tabs :deep(.el-tabs__active-bar) { background-color:#8b5cf6; }

.detail-actions { display:flex; gap:10px; justify-content:flex-end; padding-top:8px; margin-top:12px; border-top:1px solid #f0f0f0; }

/* ========== 成员卡片 inactive 态 ========== */
.member-card.mc-inactive { opacity:.7; background:#fafafa; }
.mc-avatar-off { background:#9ca3af !important; }
.mc-amount-off { color:#9ca3af !important; font-weight:400 !important; font-size:14px !important; }

/* ========== 电费号卡片 ========== */
.electric-card {
  background:#fafbff; border:1px solid #e0e7ff; border-radius:12px;
  padding:20px 24px; max-width:680px;
}
.ec-title { font-size:15px; font-weight:600; color:#6366f1; padding-bottom:12px; border-bottom:1px dashed #e0e7ff; margin-bottom:8px; }

/* ========== 成员卡片网格 ========== */
.member-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(280px,1fr)); gap:14px; }

.member-card {
  background:#fff; border:1px solid #e5e7eb; border-radius:12px;
  padding:14px 16px; display:flex; gap:12px; align-items:center;
  transition:all .2s; position:relative;
}
.member-card:hover { border-color:#8b5cf6; box-shadow:0 4px 16px rgba(139,92,246,.12); transform:translateY(-2px); }
.member-card:hover .mc-actions { opacity:1; }

.mc-avatar { width:44px; height:44px; border-radius:50%; flex-shrink:0;
  background:linear-gradient(135deg,#6366f1,#8b5cf6); color:#fff;
  font-size:18px; font-weight:600; display:flex; align-items:center; justify-content:center; }
.mc-body { flex:1; min-width:0; }
.mc-name { font-weight:600; font-size:15px; color:#1f2937; }
.mc-id { font-size:12px; color:#9ca3af; margin-top:2px; font-family:ui-monospace,Menlo,monospace; }
.mc-tags { margin-top:8px; display:flex; gap:6px; flex-wrap:wrap; }

.mc-right { text-align:right; flex-shrink:0; }
.mc-amount { font-size:18px; font-weight:700; color:#6366f1; }
.mc-actions { margin-top:6px; display:flex; gap:2px; opacity:.4; transition:opacity .2s; }

.member-add-card {
  background:#fafbff; border:2px dashed #c7d2fe; border-radius:12px;
  padding:20px; display:flex; flex-direction:column; align-items:center; justify-content:center;
  cursor:pointer; transition:all .2s; min-height:130px;
}
.member-add-card:hover { border-color:#8b5cf6; background:#f5f3ff; }
.mc-add-icon { font-size:32px; font-weight:300; color:#8b5cf6; line-height:1; }
.mc-add-text { font-size:13px; color:#6366f1; margin-top:8px; }

/* ========== 导入预览 ========== */
.import-preview-item { background:#f9fafb; border:1px solid #f3f4f6; border-radius:8px; padding:10px 12px; }
.import-preview-item:hover { border-color:#c7d2fe; background:#f5f3ff; }
.ipi-name { font-weight:600; margin-right:6px; }
.ipi-relation { color:#9ca3af; font-size:12px; }
.ipi-id { font-size:11px; color:#6b7280; font-family:ui-monospace,Menlo,monospace; margin-top:2px; padding-left:24px; }
</style>