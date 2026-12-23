package eu.toldi.infinityforlemmy.comment;

import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;

import eu.toldi.infinityforlemmy.commentfilter.CommentFilter;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

public class ParseComment {
    public static void parseComments(Executor executor, Handler handler, String response, Integer commentId,
                                     boolean expandChildren, CommentFilter commentFilter,
                                     ParseCommentListener parseCommentListener) {
        executor.execute(() -> {
            try {
                JSONArray childrenArray = new JSONObject(response).getJSONArray("comments");


                ArrayList<Comment> expandedNewComments = new ArrayList<>();
                ArrayList<Integer> moreChildrenIds = new ArrayList<>();


                Map<Integer, Comment> parsedComments = new HashMap<>();
                List<Comment> orderedComments = new ArrayList<>();
                List<Comment> topLevelComments = new ArrayList<>();
                for (int i = 0; i < childrenArray.length(); i++) {
                    Comment singleComment = parseSingleComment(childrenArray.getJSONObject(i));
                    orderedComments.add(singleComment);
                    parsedComments.put(singleComment.getId(), singleComment);
                    if (singleComment.getDepth() == 0) {
                        if (!CommentFilter.isCommentAllowed(singleComment, commentFilter)) {
                            continue;
                        }
                        topLevelComments.add(singleComment);
                    }
                }
                Comment parentComment = (commentId != null) ? parsedComments.get(commentId) : null;
                if (parentComment != null) {
                    if (parentComment.getDepth() == 0) {
                        parentComment = null;
                    } else {
                        if (CommentFilter.isCommentAllowed(parentComment, commentFilter)) {
                            expandedNewComments.add(parentComment);
                        }
                    }
                }

                for (int i = orderedComments.size() - 1; i >= 0; i--) {
                    Comment c = orderedComments.get(i);
                    //Add children to parent
                    if (c.getParentId() != null) {
                        Comment parent = parsedComments.get(c.getParentId());
                        if (parent != null) {
                            if (!CommentFilter.isCommentAllowed(c, commentFilter)) {
                                continue;
                            }
                            parent.addChild(c);
                        }
                    }
                }

                //Add all comments to newComments
                ArrayList<Comment> newComments = new ArrayList<>(topLevelComments);

                expandChildren(newComments, expandedNewComments, expandChildren);

                if (topLevelComments.isEmpty() && commentId != null) {
                    // A single comment thread shows the replies to its comment. That comment is only in the
                    // first page's response, so replies on later pages are matched by its ID.
                    boolean showsReplies = false;
                    for (Comment c : orderedComments) {
                        if (commentId.equals(c.getParentId()) && CommentFilter.isCommentAllowed(c, commentFilter)) {
                            expandedNewComments.add(c);
                            showsReplies = true;
                        }
                    }
                    if (parentComment != null && showsReplies) {
                        // Its replies are visible, so a new reply must not expand them a second time.
                        parentComment.setExpanded(true);
                    }
                }

                ArrayList<Comment> commentData;
                if (expandChildren) {
                    commentData = expandedNewComments;
                } else {
                    commentData = newComments;
                }

                handler.post(() -> parseCommentListener.onParseCommentSuccess(newComments, commentData, (newComments.size() == 0) ? null : newComments.get(0).getId(), moreChildrenIds));
            } catch (JSONException e) {
                e.printStackTrace();
                handler.post(parseCommentListener::onParseCommentFailed);
            }
        });
    }

    static void parseMoreComment(Executor executor, Handler handler, String response, boolean expandChildren,
                                 ParseCommentListener parseCommentListener) {
        executor.execute(() -> {
            try {
                JSONArray childrenArray = new JSONObject(response).getJSONArray("comments");

                ArrayList<Comment> newComments = new ArrayList<>();
                ArrayList<Comment> expandedNewComments = new ArrayList<>();
                ArrayList<Integer> moreChildrenIds = new ArrayList<>();

                // api response is a flat list of comments tree
                // process it in order and rebuild the tree
                for (int i = 0; i < childrenArray.length(); i++) {
                    JSONObject child = childrenArray.getJSONObject(i);
                    JSONObject childData = child.getJSONObject(JSONUtils.DATA_KEY);
                    if (child.getString(JSONUtils.KIND_KEY).equals(JSONUtils.KIND_VALUE_MORE)) {
                        Integer parentFullName = Integer.valueOf(childData.getString(JSONUtils.PARENT_ID_KEY));
                        JSONArray childrenIds = childData.getJSONArray(JSONUtils.CHILDREN_KEY);

                        if (childrenIds.length() != 0) {
                            ArrayList<Integer> localMoreChildrenIds = new ArrayList<>(childrenIds.length());
                            for (int j = 0; j < childrenIds.length(); j++) {
                                localMoreChildrenIds.add(childrenIds.getInt(j));
                            }

                            Comment parentComment = findCommentByFullName(newComments, parentFullName);
                            if (parentComment != null) {
                                parentComment.setHasReply(true);
                                parentComment.setMoreChildrenIds(localMoreChildrenIds);
                                parentComment.addChildren(new ArrayList<>()); // ensure children list is not null
                            } else {
                                // assume that it is parent of this call
                                moreChildrenIds.addAll(localMoreChildrenIds);
                            }
                        } else {
                            Comment parentComment = findCommentByFullName(newComments, parentFullName);
                            Comment continueThreadPlaceholder = new Comment(
                                    parentComment.getFullName(),
                                    childData.getInt(JSONUtils.DEPTH_KEY),
                                    Comment.PLACEHOLDER_CONTINUE_THREAD,
                                    parentComment.getId()
                            );


                            if (parentComment != null) {
                                parentComment.setHasReply(true);
                                parentComment.addChild(continueThreadPlaceholder, parentComment.getChildCount());
                                parentComment.setChildCount(parentComment.getChildCount());
                            } else {
                                // assume that it is parent of this call
                                newComments.add(continueThreadPlaceholder);
                            }
                        }
                    } else {
                        Comment comment = parseSingleComment(childData);
                        Integer parentFullName = comment.getParentId();

                        Comment parentComment = findCommentByFullName(newComments, parentFullName);
                        if (parentComment != null) {
                            parentComment.setHasReply(true);
                            parentComment.addChild(comment, parentComment.getChildCount());
                            parentComment.setChildCount(parentComment.getChildCount());
                        } else {
                            // assume that it is parent of this call
                            newComments.add(comment);
                        }
                    }
                }

                updateChildrenCount(newComments);
                expandChildren(newComments, expandedNewComments, expandChildren);

                ArrayList<Comment> commentData;
                if (expandChildren) {
                    commentData = expandedNewComments;
                } else {
                    commentData = newComments;
                }

                handler.post(() -> parseCommentListener.onParseCommentSuccess(newComments, commentData, null, moreChildrenIds));
            } catch (JSONException e) {
                e.printStackTrace();
                handler.post(parseCommentListener::onParseCommentFailed);
            }
        });
    }

    static void parseSentComment(Executor executor, Handler handler, String response,
                                 ParseSentCommentListener parseSentCommentListener) {
        executor.execute(() -> {
            try {
                JSONObject sentCommentData = new JSONObject(response).getJSONObject("comment_view");
                Comment comment = parseSingleComment(sentCommentData);

                handler.post(() -> parseSentCommentListener.onParseSentCommentSuccess(comment));
            } catch (JSONException e) {
                e.printStackTrace();
                String errorMessage = parseSentCommentErrorMessage(response);
                handler.post(() -> parseSentCommentListener.onParseSentCommentFailed(errorMessage));
            }
        });
    }

    private static void parseCommentRecursion(JSONArray comments, ArrayList<Comment> newCommentData,
                                              ArrayList<String> moreChildrenIds, int depth,
                                              CommentFilter commentFilter) throws JSONException {
        int actualCommentLength;

        if (comments.length() == 0) {
            return;
        }

        JSONObject more = comments.getJSONObject(comments.length() - 1).getJSONObject(JSONUtils.DATA_KEY);

        //Maybe moreChildrenIds contain only commentsJSONArray and no more info
        if (more.has(JSONUtils.COUNT_KEY)) {
            JSONArray childrenArray = more.getJSONArray(JSONUtils.CHILDREN_KEY);

            for (int i = 0; i < childrenArray.length(); i++) {
                moreChildrenIds.add(childrenArray.getString(i));
            }

            actualCommentLength = comments.length() - 1;

            if (moreChildrenIds.isEmpty() && comments.getJSONObject(comments.length() - 1).getString(JSONUtils.KIND_KEY).equals(JSONUtils.KIND_VALUE_MORE)) {
                //newCommentData.add(new Comment(more.getString(JSONUtils.PARENT_ID_KEY), more.getInt(JSONUtils.DEPTH_KEY), Comment.PLACEHOLDER_CONTINUE_THREAD));
                return;
            }
        } else {
            actualCommentLength = comments.length();
        }

        for (int i = 0; i < actualCommentLength; i++) {
            JSONObject data = comments.getJSONObject(i).getJSONObject(JSONUtils.DATA_KEY);
            Comment singleComment = parseSingleComment(data);
            newCommentData.add(singleComment);
        }
    }

    public static int getChildCount(Comment comment) {
        if (comment.getChildren() == null) {
            return 0;
        }
        int count = 0;
        for (Comment c : comment.getChildren()) {
            count += getChildCount(c);
        }
        return comment.getChildren().size() + count;
    }

    private static void expandChildren(ArrayList<Comment> comments, ArrayList<Comment> visibleComments,
                                       boolean setExpanded) {
        for (Comment c : comments) {
            visibleComments.add(c);
            if (c.hasReply()) {
                if (setExpanded) {
                    c.setExpanded(true);
                }
                expandChildren(c.getChildren(), visibleComments, setExpanded);
            } else {
                c.setExpanded(true);
            }
            if (c.getChildCount() > 0 && c.getChildCount() > getChildCount(c)) {
                //Add a load more placeholder
                Comment placeholder = new Comment(c.getFullName(), c.getDepth() + 1, Comment.PLACEHOLDER_LOAD_MORE_COMMENTS, c.getId());
                visibleComments.add(placeholder);
                c.addChild(placeholder, c.getChildren().size());
            }
        }
    }


    /** Reads a comment view, as in the comments of a post, in the inbox or in the results of a search. */
    public static Comment parseSingleComment(JSONObject view) throws JSONException {
        JSONObject comment = view.getJSONObject("comment");
        JSONObject creator = view.getJSONObject("creator");
        JSONObject post = view.getJSONObject("post");
        JSONObject community = view.getJSONObject("community");
        JSONObject counts = view.getJSONObject("counts");

        String content = comment.getString("content");
        String authorName = creator.getString("name");
        BasicUserInfo author = new BasicUserInfo(creator.getInt("id"), authorName,
                LemmyUtils.fullName(authorName, creator.getString("actor_id")), JSONUtils.text(creator, "avatar"),
                JSONUtils.text(creator, "display_name", authorName));
        String communityName = community.getString("name");

        // The counts contain the own vote, which the app adds itself.
        int vote = view.optInt("my_vote");
        int upvotes = counts.getInt("upvotes") - (vote > 0 ? 1 : 0);
        int downvotes = counts.getInt("downvotes") - (vote < 0 ? 1 : 0);

        // Such as "0.12.34" for comment 34, which answers comment 12
        String[] path = comment.getString("path").split(Pattern.quote("."));
        int depth = path.length - 2;
        int childCount = counts.getInt("child_count");

        Comment read = new Comment(comment.getInt("id"), post.getInt("id"), author,
                LemmyUtils.dateStringToMills(comment.getString("published")), content, content,
                communityName, LemmyUtils.fullName(communityName, community.getString("actor_id")),
                depth > 0 ? Integer.valueOf(path[depth]) : null, downvotes, upvotes, vote,
                creator.getInt("id") == post.getInt("creator_id"), view.optBoolean("creator_is_moderator"),
                view.optBoolean("creator_is_admin"), comment.getString("ap_id"), depth, false, childCount > 0,
                view.optBoolean("saved"), comment.optBoolean("deleted"), comment.optBoolean("removed"),
                LemmyUtils.dateStringToMills(JSONUtils.text(comment, "updated")), path);
        read.setChildCount(childCount);
        read.setPostTitle(JSONUtils.text(post, "name"));
        return read;
    }

    @Nullable
    private static String parseSentCommentErrorMessage(String response) {
        try {
            JSONObject responseObject = new JSONObject(response).getJSONObject(JSONUtils.JSON_KEY);

            if (responseObject.getJSONArray(JSONUtils.ERRORS_KEY).length() != 0) {
                JSONArray error = responseObject.getJSONArray(JSONUtils.ERRORS_KEY)
                        .getJSONArray(responseObject.getJSONArray(JSONUtils.ERRORS_KEY).length() - 1);
                if (error.length() != 0) {
                    String errorString;
                    if (error.length() >= 2) {
                        errorString = error.getString(1);
                    } else {
                        errorString = error.getString(0);
                    }
                    return errorString.substring(0, 1).toUpperCase() + errorString.substring(1);
                } else {
                    return null;
                }
            } else {
                return null;
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        return null;
    }

    @Nullable
    private static Comment findCommentByFullName(@NonNull List<Comment> comments, @NonNull Integer fullName) {
        for (Comment comment : comments) {
            if (comment.getId() == fullName &&
                    comment.getPlaceholderType() == Comment.NOT_PLACEHOLDER) {
                return comment;
            }
            if (comment.getChildren() != null) {
                Comment result = findCommentByFullName(comment.getChildren(), fullName);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static void updateChildrenCount(@NonNull List<Comment> comments) {
        for (Comment comment: comments) {
            comment.setChildCount(getChildCount(comment));
            if (comment.getChildren() != null) {
                updateChildrenCount(comment.getChildren());
            }
        }
    }

    public interface ParseCommentListener {
        void onParseCommentSuccess(ArrayList<Comment> topLevelComments, ArrayList<Comment> expandedComments, Integer parentId,
                                   ArrayList<Integer> moreChildrenIds);

        void onParseCommentFailed();
    }

    interface ParseSentCommentListener {
        void onParseSentCommentSuccess(Comment comment);

        void onParseSentCommentFailed(@Nullable String errorMessage);
    }
}
