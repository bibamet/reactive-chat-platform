def sort_array:
    if type == "array" then
        sort
    else
        .
    end;

if type != "object" then
    error("IAM policy must be an object")
elif (.Statement | type) != "array" then
    error("Statement must be an array")
elif (.Statement | length) == 0 then
    error("Statement must not be empty")
elif any(.Statement[]; type != "object") then
    error("Statement entries must be objects")
else
    .Statement |= (
        map(
            with_entries(
                if (
                    .key == "Action"
                    or .key == "NotAction"
                    or .key == "Resource"
                    or .key == "NotResource"
                ) then
                    .value |= sort_array
                else
                    .
                end
            )
        )
        | sort
    )
end
