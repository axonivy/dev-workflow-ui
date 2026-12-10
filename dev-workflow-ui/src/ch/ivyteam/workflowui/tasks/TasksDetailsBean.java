package ch.ivyteam.workflowui.tasks;

import java.io.Serializable;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;

import jakarta.faces.event.PhaseEvent;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;

import org.primefaces.model.menu.MenuModel;

import ch.ivyteam.ivy.environment.Ivy;
import ch.ivyteam.ivy.security.IRole;
import ch.ivyteam.ivy.security.ISession;
import ch.ivyteam.ivy.security.IUser;
import ch.ivyteam.ivy.workflow.ITask;
import ch.ivyteam.ivy.workflow.IWorkflowContext;
import ch.ivyteam.ivy.workflow.IWorkflowSession;
import ch.ivyteam.ivy.workflow.TaskState;
import ch.ivyteam.workflowui.casemap.SidestepUtil;
import ch.ivyteam.workflowui.util.RedirectUtil;
import ch.ivyteam.workflowui.util.ResponseHelper;
import ch.ivyteam.workflowui.util.TaskUtil;
import ch.ivyteam.workflowui.util.UserUtil;

@Named
@ViewScoped
public class TasksDetailsBean implements Serializable {

  private String selectedTaskId;
  private TaskDetailModel selectedTask;
  private boolean showUsers = true;
  private String delegateMember;
  private String viewerLink;

  public String getSelectedTaskId() {
    return selectedTaskId;
  }

  public TaskDetailModel getSelectedTask() {
    return selectedTask;
  }

  public void setSelectedTaskId(String selectedTaskId) {
    this.selectedTaskId = selectedTaskId;
    var task = TaskUtil.getTaskById(selectedTaskId);
    if (task == null) {
      ResponseHelper.notFound("Task " + selectedTaskId + " does not exist");
      return;
    }
    this.selectedTask = new TaskDetailModel(task);
  }

  public String getExecuteTaskLink() {
    return TaskUtil.createTaskUrl(selectedTask);
  }

  public MenuModel getSidestepsMenuModel() {
    return SidestepUtil.createMenuModel(selectedTask.getSidesteps());
  }

  public void reset() {
    var itask = loadTask();
    itask.reset();
    selectedTask = new TaskDetailModel(itask);
  }

  public void park() {
    var itask = loadTask();
    IWorkflowSession.current().parkTask(itask);
    selectedTask = new TaskDetailModel(itask);
  }

  public void destroy() {
    var itask = loadTask();
    itask.destroy();
    selectedTask = new TaskDetailModel(itask);
  }

  public void expireTask() {
    var itask = loadTask();
    itask.setExpiryTimestamp(new Date());
    selectedTask = new TaskDetailModel(itask);
  }

  public void clearDelay() {
    var itask = loadTask();
    itask.setDelayTimestamp(null);
    selectedTask = new TaskDetailModel(itask);
  }

  private ITask loadTask() {
    return IWorkflowContext.current().findTask(selectedTask.getUuid());
  }

  public String getDelegateMember() {
    return delegateMember;
  }

  public void setDelegateMember(String delegateMember) {
    this.delegateMember = delegateMember;
  }

  public void setShowUsers(boolean showUsers) {
    this.showUsers = showUsers;
  }

  public boolean isShowUsers() {
    return showUsers;
  }

  public List<IUser> getAllUsers() {
    return UserUtil.getUsers();
  }

  public List<IRole> getAllRoles() {
    return Ivy.security().roles().all();
  }

  public void delegateTask() {
    var itask = loadTask();
    if (!TaskModel.canDelegate(itask)) {
      RedirectUtil.redirect();
      return;
    }

    var member = Ivy.security().members().find(delegateMember);
    if (member != null) {
      itask.responsibles().set(member);
      selectedTask = new TaskDetailModel(itask);
    }
  }

  public boolean canDelegate() {
    return selectedTask.canDelegate();
  }

  public void redirectIfCantResume(PhaseEvent event) {
    if (selectedTask == null && RedirectUtil.viewParamsPending(event)) {
      return;
    }
    if (!canResume()) {
      RedirectUtil.redirect();
    }
  }

  private boolean canResume() {
    return selectedTask != null && TaskUtil.canResume(selectedTask.getUuid());
  }

  private final EnumSet<TaskState> activeTaskStates = EnumSet.of(
      TaskState.DONE,
      TaskState.READY_FOR_JOIN,
      TaskState.JOINING,
      TaskState.JOIN_FAILED,
      TaskState.CREATED,
      TaskState.RESUMED,
      TaskState.PARKED,
      TaskState.DESTROYED);

  public boolean showInfoBanner() {
    return isResponsible() && activeTaskStates.contains(selectedTask.getState());
  }

  public String getInfoBannerSeverity() {
    boolean validState = selectedTask.getState() == TaskState.RESUMED
        || selectedTask.getState() == TaskState.CREATED;
    boolean notCurrentSession = selectedTask.getWorkerSession() != ISession.current();
    return validState && notCurrentSession && isResponsible() && currentIsWorkerUser() ? "warn" : "info";
  }

  public String getInfoBannerMessageCmsPath() {
    return switch (selectedTask.getState()) {
      case PARKED -> parkedInfoBannerMessage();
      case CREATED, RESUMED -> workingInfoBannerMessage();
      case DONE, READY_FOR_JOIN, JOINING, JOIN_FAILED -> completedInfoBannerMessage();
      case DESTROYED -> "/task/destroyed";
      default -> "/task/invalid";
    };
  }

  private String parkedInfoBannerMessage() {
    if (currentIsWorkerUser()) {
      return "/task/parkedByCurrent";
    }
    return "/task/parkedByOther";
  }

  private String workingInfoBannerMessage() {
    if (currentIsWorkerUser()) {
      return "/task/workingOn";
    }
    return "/task/canNotWork";
  }

  private String completedInfoBannerMessage() {
    if (currentIsWorkerUser()) {
      return "/task/completedByCurrent";
    }
    return "/task/completedByOther";
  }

  public String getWorkerUserName() {
    var user = selectedTask.getWorkerUser();
    if (user == null) {
      return "";
    }
    return user.getName();
  }

  private boolean isResponsible() {
    return selectedTask.getResponsibles().stream().anyMatch(r -> r.isMember(ISession.current()));
  }

  private boolean currentIsWorkerUser() {
    return selectedTask.getWorkerUser().equals(ISession.current().getSessionUser());
  }

  public String getViewerLink() {
    return viewerLink;
  }

  public void setViewerLink() {
    this.viewerLink = selectedTask.getViewerLink();
  }
}
