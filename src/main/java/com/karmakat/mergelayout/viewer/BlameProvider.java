package com.karmakat.mergelayout.viewer;

import com.intellij.diff.DiffVcsDataKeys;
import com.intellij.diff.contents.DiffContent;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.vcs.AbstractVcs;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.actions.AnnotateToggleAction;
import com.intellij.openapi.vcs.annotate.FileAnnotation;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.vcs.AnnotationProviderEx;
import com.intellij.vcsUtil.VcsUtil;
import com.karmakat.mergelayout.ui.MergeLayoutNotifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * "Annotate with Git Blame" for the Left and Right editors of the stacked viewer, like the native merge viewer: the
 * platform's own Annotate action asks the providers of this extension point whether it applies to the editor in the
 * event. The revision to annotate comes from the content's revision info (set by the merge dialog); the Result is not
 * annotated, as in the native viewer (it is the local file).
 */
public final class BlameProvider implements AnnotateToggleAction.Provider {
    private static final Logger LOG = Logger.getInstance(BlameProvider.class);

    /** The content an editor of ours shows; only editors that carry it can be annotated. */
    static final Key<DiffContent> CONTENT = Key.create("MergeLayout.blameContent");
    private static final Key<Boolean> LOADING = Key.create("MergeLayout.blameLoading");

    @Override
    public boolean isEnabled(@NotNull AnActionEvent e) {
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        if (editor == null || editor.getUserData(CONTENT) == null) return false;
        return editor.getGutter().isAnnotationsShown() || source(e.getProject(), editor) != null;
    }

    @Override
    public boolean isSuspended(@NotNull AnActionEvent e) {
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        return editor != null && Boolean.TRUE.equals(editor.getUserData(LOADING));
    }

    @Override
    public boolean isAnnotated(@NotNull AnActionEvent e) {
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        return editor != null && editor.getGutter().isAnnotationsShown();
    }

    @Override
    public void perform(@NotNull AnActionEvent e, boolean selected) {
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        Project project = e.getProject();
        if (editor == null || project == null) return;
        if (!selected) {
            editor.getGutter().closeAllAnnotations();
            return;
        }
        Source source = source(project, editor);
        if (source == null) return;
        editor.putUserData(LOADING, true);
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            FileAnnotation annotation = null;
            VcsException failure = null;
            try {
                annotation = source.provider.annotate(source.path, source.revision);
            }
            catch (VcsException ex) {
                failure = ex;
            }
            FileAnnotation loaded = annotation;
            VcsException error = failure;
            ApplicationManager.getApplication().invokeLater(() -> {
                editor.putUserData(LOADING, null);
                if (editor.isDisposed() || project.isDisposed()) return;
                if (error != null) {
                    LOG.warn(error);
                    MergeLayoutNotifier.notifyBlameFailed(project, error.getMessage());
                }
                else if (loaded != null) {
                    AnnotateToggleAction.doAnnotate(editor, project, loaded, source.vcs);
                }
            });
        });
    }

    private record Source(AbstractVcs vcs, AnnotationProviderEx provider, FilePath path, VcsRevisionNumber revision) {
    }

    /** What is needed to annotate the editor's content, or null when its revision is unknown or not annotatable. */
    private static @Nullable Source source(@Nullable Project project, @NotNull Editor editor) {
        DiffContent content = editor.getUserData(CONTENT);
        if (project == null || content == null) return null;
        Pair<FilePath, VcsRevisionNumber> info = content.getUserData(DiffVcsDataKeys.REVISION_INFO);
        if (info == null || info.first == null || info.second == null || info.second == VcsRevisionNumber.NULL) return null;
        AbstractVcs vcs = VcsUtil.getVcsFor(project, info.first);
        if (vcs == null || !(vcs.getAnnotationProvider() instanceof AnnotationProviderEx provider)) return null;
        if (!provider.isAnnotationValid(info.first, info.second)) return null;
        return new Source(vcs, provider, info.first, info.second);
    }
}
